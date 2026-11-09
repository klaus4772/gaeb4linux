package com.example.gaebviewer.application.gaeb;

import com.example.gaebviewer.domain.GaebPosition;
import com.example.gaebviewer.domain.GaebTextComplement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Writes editor changes back into GAEB XML while preserving unrelated document content.
 */
@Service
public class GaebExportService {

    private static final Logger LOGGER = LoggerFactory.getLogger(GaebExportService.class);

    private final GaebFormatConverter formatConverter;

    public GaebExportService(GaebFormatConverter formatConverter) {
        this.formatConverter = formatConverter;
    }

    /**
     * Returns a copy of {@code originalXml} with the unit price (UP) and total price (TP)
     * of each position updated to match the values currently held in {@code positions}.
     * Positions whose unit price is {@code null} are left unchanged in the XML.
     *
     * @param originalXml the raw bytes of the uploaded GAEB XML file
     * @param positions   the (possibly price-edited) positions from the in-memory model
     * @return a byte array containing the updated XML
     */
    public byte[] exportWithPrices(byte[] originalXml, List<GaebPosition> positions) {
        // Index by position number for O(1) lookup during DOM traversal
        Map<String, GaebPosition> byNumber = positions.stream()
                .filter(p -> p.getNumber() != null)
                .collect(Collectors.toMap(
                        GaebPosition::getNumber,
                        p -> p,
                        (a, b) -> a   // keep first on duplicate keys
                ));

        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            DocumentBuilder db = dbf.newDocumentBuilder();
            Document doc = db.parse(new ByteArrayInputStream(originalXml));

            updatePricesInDom(doc.getDocumentElement(), new ArrayList<>(), byNumber);

            return serializeDocument(doc, originalXml);

        } catch (Exception e) {
            throw new RuntimeException("GAEB XML export failed", e);
        }
    }

    /**
     * Exports the current editor state, applying edits, deletions, renumbering and new
     * positions to the original document while preserving its unrelated GAEB metadata.
     */
    public byte[] exportCurrentState(byte[] originalXml, List<GaebPosition> positions) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            Document doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(originalXml));
            ensureBoQBody(doc);

            Map<String, Element> originalElements = new LinkedHashMap<>();
            collectPositionElements(doc.getDocumentElement(), new ArrayList<>(), originalElements);
            Map<String, ExportElement> currentElements = new LinkedHashMap<>();
            Map<String, Element> generatedCategories = new LinkedHashMap<>();
            var retainedOriginalNumbers = new HashSet<String>();

            for (int i = 0; i < positions.size(); i++) {
                GaebPosition position = positions.get(i);
                if (position.getNumber() == null || position.getNumber().isBlank()) {
                    throw new IllegalArgumentException("GAEB position number must not be blank");
                }
                Element element = position.getOriginalNumber() == null
                        ? null
                        : originalElements.get(position.getOriginalNumber());
                if (element != null && isHierarchyStage(element) != position.isHierarchyStage()) {
                    element = null;
                }
                if (element != null) {
                    retainedOriginalNumbers.add(position.getOriginalNumber());
                }
                if (element == null) {
                    element = position.isHierarchyStage()
                            ? createHierarchyStage(doc, position)
                            : createItem(doc, position);
                } else {
                    updatePositionElement(element, position);
                }
                element.setAttribute("RNoPart", lastSegment(position.getNumber()));
                if (currentElements.putIfAbsent(position.getNumber(), new ExportElement(element, i)) != null) {
                    throw new IllegalArgumentException("Duplicate GAEB position number: " + position.getNumber());
                }
            }

            for (Map.Entry<String, Element> original : originalElements.entrySet()) {
                if (!retainedOriginalNumbers.contains(original.getKey())) {
                    Node node = original.getValue();
                    node.getParentNode().removeChild(node);
                } else {
                    Element element = original.getValue();
                    if (element.getParentNode() != null) {
                        element.getParentNode().removeChild(element);
                    }
                }
            }

            currentElements.entrySet().stream()
                    .sorted((left, right) -> {
                        int depthOrder = Integer.compare(
                                pathDepth(left.getKey()), pathDepth(right.getKey()));
                        return depthOrder != 0
                                ? depthOrder
                                : Integer.compare(left.getValue().order(), right.getValue().order());
                    })
                    .forEach(entry -> {
                        Element target = insertionContainer(
                                doc, currentElements, generatedCategories,
                                parentNumber(entry.getKey()), entry.getValue().element());
                        target.appendChild(entry.getValue().element());
                    });

            return serializeDocument(doc, originalXml);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("GAEB XML export failed", e);
        }
    }

    private void collectPositionElements(Element element,
                                         List<String> ancestorPath,
                                         Map<String, Element> elementsByNumber) {
        String rNoPart = element.getAttribute("RNoPart").trim();
        List<String> currentPath = ancestorPath;
        if (!rNoPart.isEmpty()) {
            currentPath = new ArrayList<>(ancestorPath);
            currentPath.add(rNoPart);
            elementsByNumber.putIfAbsent(String.join(".", currentPath), element);
        }
        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element child) {
                collectPositionElements(child, currentPath, elementsByNumber);
            }
        }
    }

    private void updatePositionElement(Element element, GaebPosition position) {
        if (isHierarchyStage(element)) {
            setRichText(element, "LblTx", position.getShortText());
            return;
        }

        setDirectChildText(element, "Qty", decimalOrNull(position.getQuantity()));
        setDirectChildText(element, "QU", position.getUnit());
        setDirectChildText(element, "UP", decimalOrNull(position.getUnitPrice()));
        setDirectChildText(element, "TP", position.getUnitPrice() == null
                ? null : position.getTotalPrice().toPlainString());

        Element description = childElement(element, "Description");
        if (description == null) {
            description = appendElement(element, "Description");
        }
        Element completeText = getOrAppend(description, "CompleteText");
        Element detailText = getOrAppend(completeText, "DetailTxt");
        setRichText(detailText, "Text", position.getLongText());
        Element outlineText = getOrAppend(completeText, "OutlineText");
        Element outlTxt = getOrAppend(outlineText, "OutlTxt");
        setRichText(outlTxt, "TextOutlTxt", position.getShortText());
        updateBidderTextComplements(element, position);
    }

    private Element createItem(Document doc, GaebPosition position) {
        Element item = doc.createElementNS(namespaceUri(doc.getDocumentElement()), "Item");
        item.setAttribute("ID", "NEW" + UUID.randomUUID().toString().replace("-", "").toUpperCase());
        item.setAttribute("RNoPart", lastSegment(position.getNumber()));
        appendTextElement(item, "Qty", decimalOrNull(position.getQuantity()));
        appendTextElement(item, "QU", position.getUnit());
        Element description = appendElement(item, "Description");
        description.setAttribute("ID", "DESC" + UUID.randomUUID().toString().replace("-", "").toUpperCase());
        Element completeText = appendElement(description, "CompleteText");
        Element detailText = appendElement(completeText, "DetailTxt");
        setRichText(detailText, "Text", position.getLongText());
        Element outlineText = appendElement(completeText, "OutlineText");
        Element outlTxt = appendElement(outlineText, "OutlTxt");
        setRichText(outlTxt, "TextOutlTxt", position.getShortText());
        if (position.getUnitPrice() != null) {
            appendTextElement(item, "UP", position.getUnitPrice().toPlainString());
            appendTextElement(item, "TP", position.getTotalPrice().toPlainString());
        }
        updateBidderTextComplements(item, position);
        return item;
    }

    private Element createHierarchyStage(Document doc, GaebPosition position) {
        Element category = doc.createElementNS(namespaceUri(doc.getDocumentElement()), "BoQCtgy");
        category.setAttribute("RNoPart", lastSegment(position.getNumber()));
        setRichText(category, "LblTx", position.getShortText());
        return category;
    }

    private boolean isHierarchyStage(Element element) {
        return "BoQCtgy".equals(localName(element));
    }

    private Element insertionContainer(Document doc,
                                       Map<String, ExportElement> currentElements,
                                       Map<String, Element> generatedCategories,
                                       String parentNumber,
                                       Element child) {
        if (parentNumber != null) {
            ExportElement currentParent = currentElements.get(parentNumber);
            Element parent = currentParent == null ? generatedCategories.get(parentNumber) : currentParent.element();
            if (parent == null) {
                Element category = doc.createElementNS(namespaceUri(doc.getDocumentElement()), "BoQCtgy");
                category.setAttribute("RNoPart", lastSegment(parentNumber));
                Element target = insertionContainer(doc, currentElements, generatedCategories,
                        parentNumber(parentNumber), category);
                target.appendChild(category);
                generatedCategories.put(parentNumber, category);
                parent = category;
            }
            if ("BoQCtgy".equals(localName(parent))) {
                Element boqBody = getOrAppend(parent, "BoQBody");
                return "Item".equals(localName(child)) ? getOrAppend(boqBody, "Itemlist") : boqBody;
            }
            if ("Item".equals(localName(parent))) {
                throw new IllegalArgumentException(
                        "A GAEB hierarchy stage or position cannot be nested below an Item");
            }
        }

        Element boqBody = firstElement(doc.getDocumentElement(), "BoQBody");
        if (boqBody == null) {
            boqBody = ensureBoQBody(doc);
        }
        return "Item".equals(localName(child)) ? getOrAppend(boqBody, "Itemlist") : boqBody;
    }

    private Element ensureBoQBody(Document doc) {
        Element existing = firstElement(doc.getDocumentElement(), "BoQBody");
        if (existing != null) {
            return existing;
        }

        Element root = doc.getDocumentElement();
        if (root.getNamespaceURI() == null) {
            root.setAttributeNS(XMLConstants.XMLNS_ATTRIBUTE_NS_URI, "xmlns",
                    "http://www.gaeb.de/GAEB_DA_XML/DA86/3.3");
        }
        Element gaebInfo = getOrAppend(root, "GAEBInfo");
        if (childElement(gaebInfo, "Version") == null) {
            appendTextElement(gaebInfo, "Version", "3.3");
        }
        Element award = getOrAppend(root, "Award");
        if (childElement(award, "DP") == null) {
            appendTextElement(award, "DP", "86");
        }
        Element boq = getOrAppend(award, "BoQ");
        getOrAppend(boq, "BoQInfo");
        Element boqBody = getOrAppend(boq, "BoQBody");
        getOrAppend(boqBody, "Itemlist");
        return boqBody;
    }

    private Element firstElement(Element root, String name) {
        if (name.equals(localName(root))) {
            return root;
        }
        NodeList nodes = root.getElementsByTagNameNS("*", name);
        return nodes.getLength() == 0 ? null : (Element) nodes.item(0);
    }

    private Element childElement(Element parent, String name) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element child && name.equals(localName(child))) {
                return child;
            }
        }
        return null;
    }

    private Element getOrAppend(Element parent, String name) {
        Element child = childElement(parent, name);
        return child == null ? appendElement(parent, name) : child;
    }

    private Element appendElement(Element parent, String name) {
        Element child = parent.getOwnerDocument().createElementNS(
                namespaceUri(parent),
                name);
        parent.appendChild(child);
        return child;
    }

    private String namespaceUri(Element element) {
        return element.getNamespaceURI() == null
                ? element.getOwnerDocument().getDocumentElement().getAttribute("xmlns")
                : element.getNamespaceURI();
    }

    private void appendTextElement(Element parent, String name, String value) {
        if (value != null) {
            Element child = appendElement(parent, name);
            child.setTextContent(value);
        }
    }

    private void setDirectChildText(Element parent, String name, String value) {
        Element child = childElement(parent, name);
        if (value == null) {
            if (child != null) {
                parent.removeChild(child);
            }
            return;
        }
        if (child == null) {
            child = parent.getOwnerDocument().createElementNS(namespaceUri(parent), name);
            int rank = gaebElementRank(name);
            NodeList children = parent.getChildNodes();
            Node before = null;
            for (int i = 0; i < children.getLength(); i++) {
                if (children.item(i) instanceof Element sibling
                        && gaebElementRank(localName(sibling)) > rank) {
                    before = sibling;
                    break;
                }
            }
            parent.insertBefore(child, before);
        }
        child.setTextContent(value);
    }

    private int gaebElementRank(String name) {
        return switch (name) {
            case "Qty" -> 1;
            case "QU" -> 2;
            case "Description" -> 3;
            case "UP" -> 4;
            case "TP" -> 5;
            default -> Integer.MAX_VALUE;
        };
    }

    private void setRichText(Element parent, String name, String value) {
        Element text = getOrAppend(parent, name);
        replaceWithParagraphText(text, value);
    }

    private void replaceWithParagraphText(Element text, String value) {
        while (text.hasChildNodes()) {
            text.removeChild(text.getFirstChild());
        }
        Element paragraph = appendElement(text, "p");
        Element span = appendElement(paragraph, "span");
        span.setTextContent(value == null ? "" : value);
    }

    private String localName(Element element) {
        return element.getLocalName() == null ? element.getNodeName() : element.getLocalName();
    }

    private String decimalOrNull(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    private String lastSegment(String number) {
        int separator = number.lastIndexOf('.');
        return separator < 0 ? number : number.substring(separator + 1);
    }

    private String parentNumber(String number) {
        int separator = number.lastIndexOf('.');
        return separator < 0 ? null : number.substring(0, separator);
    }

    private int pathDepth(String number) {
        return (int) number.chars().filter(character -> character == '.').count();
    }

    private record ExportElement(Element element, int order) {
    }

    // -----------------------------------------------------------------------
    // DOM traversal
    // -----------------------------------------------------------------------

    private void updatePricesInDom(Node node, List<String> ancestorPath,
                                   Map<String, GaebPosition> byNumber) {
        if (node.getNodeType() != Node.ELEMENT_NODE) return;

        Element element = (Element) node;
        String rNoPart = element.getAttribute("RNoPart").trim();

        List<String> currentPath = ancestorPath;
        if (!rNoPart.isEmpty()) {
            currentPath = new ArrayList<>(ancestorPath);
            currentPath.add(rNoPart);

            String positionNumber = String.join(".", currentPath);
            GaebPosition pos = byNumber.get(positionNumber);
            if (pos != null) {
                if (pos.getUnitPrice() != null) {
                    setDirectChildText(element, "UP", pos.getUnitPrice().toPlainString());
                    BigDecimal total = pos.getTotalPrice();
                    if (total.compareTo(BigDecimal.ZERO) != 0) {
                        setDirectChildText(element, "TP", total.toPlainString());
                    }
                    LOGGER.debug("Updated prices for position {}: UP={} TP={}",
                            positionNumber, pos.getUnitPrice(), total);
                }
                updateBidderTextComplements(element, pos);
            }
        }

        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            updatePricesInDom(children.item(i), currentPath, byNumber);
        }
    }

    private void updateBidderTextComplements(Element positionElement, GaebPosition position) {
        if (!position.hasBidderTextComplements()) {
            return;
        }

        Element description = getOrAppend(positionElement, "Description");
        Element completeText = getOrAppend(description, "CompleteText");
        Element detailTxt = getOrAppend(completeText, "DetailTxt");
        Element complTSB = childElement(completeText, "ComplTSB");
        if (complTSB == null) {
            complTSB = completeText.getOwnerDocument().createElementNS(namespaceUri(completeText), "ComplTSB");
            completeText.insertBefore(complTSB, detailTxt);
        }
        complTSB.setTextContent("Yes");

        NodeList children = detailTxt.getChildNodes();
        Map<String, Element> existing = new LinkedHashMap<>();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element child
                    && "TextComplement".equals(localName(child))
                    && "Bidder".equalsIgnoreCase(child.getAttribute("Kind"))) {
                existing.putIfAbsent(child.getAttribute("MarkLbl"), child);
            }
        }

        for (GaebTextComplement complement : position.getBidderTextComplements()) {
            String markLabel = complement.getMarkLabel() == null ? "" : complement.getMarkLabel();
            Element textComplement = existing.get(markLabel);
            if (textComplement == null) {
                textComplement = appendElement(detailTxt, "TextComplement");
            }
            textComplement.setAttribute("Kind", "Bidder");
            textComplement.setAttribute("MarkLbl", markLabel);
            textComplement.setAttribute("Empty", complement.isRequired() ? "No" : "Yes");
            setDirectChildText(textComplement, "ComplCaption", complement.getCaption());
            setDirectChildText(textComplement, "ComplBody", complement.getBody());
            setDirectChildText(textComplement, "ComplTail", complement.getTail());
        }
    }

    // -----------------------------------------------------------------------
    // Serialisation
    // -----------------------------------------------------------------------

    private byte[] serializeDocument(Document doc, byte[] originalXml) throws Exception {
        Transformer transformer = TransformerFactory.newInstance().newTransformer();

        // Detect encoding from original XML declaration; fall back to UTF-8
        String encoding = detectEncoding(originalXml);
        transformer.setOutputProperty(OutputKeys.ENCODING, encoding);

        // Preserve the XML declaration
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");

        // Do NOT reformat — keep original indentation to minimise diff noise
        transformer.setOutputProperty(OutputKeys.INDENT, "no");

        ByteArrayOutputStream out = new ByteArrayOutputStream(originalXml.length);
        transformer.transform(new DOMSource(doc), new StreamResult(out));
        return out.toByteArray();
    }

    private String detectEncoding(byte[] xmlBytes) {
        return formatConverter.detectEncoding(xmlBytes);
    }
}

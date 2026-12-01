package com.example.gaebviewer.infrastructure.gaeb;

import com.example.gaebviewer.application.gaeb.GaebImporter;
import com.example.gaebviewer.application.gaeb.PriceNumberParser;
import com.example.gaebviewer.domain.GaebBoQ;
import com.example.gaebviewer.domain.GaebPosition;
import com.example.gaebviewer.domain.GaebProject;
import org.springframework.stereotype.Component;
import org.w3c.dom.*;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.XMLConstants;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Component
public class GaebXmlParser implements GaebImporter {

    @Override
    public GaebProject importGaeb(InputStream inputStream) {
        return parse(inputStream);
    }

    public GaebProject parse(InputStream inputStream) {
        return parse(inputStream, false);
    }

    public GaebProject parseItems(InputStream inputStream) {
        return parse(inputStream, true);
    }

    private GaebProject parse(InputStream inputStream, boolean itemsOnly) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");

            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(inputStream);

            Element root = doc.getDocumentElement();
            if (itemsOnly && !"GAEB".equals(localName(root))) {
                throw new IllegalArgumentException("Die Datei enthält kein GAEB-Dokument.");
            }
            String namespace = root.getNamespaceURI();

            GaebProject project = new GaebProject();
            project.setGaebVersion(namespace);

            GaebBoQ boq = new GaebBoQ();
            boq.setTitle("Leistungsverzeichnis");
            project.addBoQ(boq);

            walkPositions(root, new ArrayList<>(), boq, itemsOnly);

            return project;

        } catch (Exception e) {
            throw new RuntimeException("Fehler beim GAEB Parsing", e);
        }
    }

    /**
     * Recursively walks the GAEB DOM tree, tracking the chain of ancestor RNoPart values (the
     * nested BoQCtgy hierarchy levels defined by BoQInfo/BoQBkdn) so each position's
     * Ordnungszahl reflects its full hierarchical path (e.g. "1.2.12"), not just its own
     * RNoPart, joined by dots as GAEB specifies.
     */
    private void walkPositions(Element el, List<String> ancestorPath, GaebBoQ boq, boolean itemsOnly) {
        String rNoPart = el.getAttribute("RNoPart");
        boolean hasRNoPart = rNoPart != null && !rNoPart.isBlank();

        List<String> childPath = ancestorPath;

        if (hasRNoPart || (itemsOnly && "Item".equals(localName(el)))) {
            List<String> fullPath = new ArrayList<>(ancestorPath);
            if (hasRNoPart) fullPath.add(rNoPart.trim());
            childPath = fullPath;

            if (!itemsOnly || "Item".equals(localName(el))) {
                boq.addPosition(readPosition(el, fullPath, itemsOnly));
            }
        }

        NodeList children = el.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                walkPositions((Element) child, childPath, boq, itemsOnly);
            }
        }
    }

    private GaebPosition readPosition(Element el, List<String> fullPath, boolean itemsOnly) {
        GaebPosition position = new GaebPosition();
        position.setNumber(String.join(".", fullPath));
        position.setOriginalNumber(position.getNumber());
        position.setHierarchyStage("BoQCtgy".equals(localName(el)));
        String lblTx = firstDirectChildText(el, "LblTx");
        if (lblTx != null && !lblTx.isBlank()) {
            position.setShortText(lblTx.trim());
            if (!position.isHierarchyStage()) position.setLongText(lblTx.trim());
        } else {
            NodeList outlineNodes = el.getElementsByTagNameNS("*", "OutlineText");
            if (outlineNodes.getLength() > 0) {
                String t = itemsOnly ? extractRichText(outlineNodes.item(0)) : recursiveExtractText(outlineNodes.item(0));
                if (!t.isBlank()) position.setShortText(t.trim());
            }
            NodeList detailTxtNodes = el.getElementsByTagNameNS("*", "DetailTxt");
            if (detailTxtNodes.getLength() > 0) {
                String t = itemsOnly ? extractRichText(detailTxtNodes.item(0)) : recursiveExtractText(detailTxtNodes.item(0));
                if (!t.isBlank()) position.setLongText(t.trim());
            }
            if (position.getLongText() == null && position.getShortText() != null) {
                position.setLongText(position.getShortText());
            }
        }
        String qty = firstDirectChildText(el, "Qty");
        if (qty != null) position.setQuantity(parseBigDecimal(qty, itemsOnly));
        String unit = firstDirectChildText(el, "QU");
        if (unit != null) position.setUnit(unit);
        String up = firstDirectChildText(el, "UP");
        if (up != null) position.setUnitPrice(parseBigDecimal(up, itemsOnly));
        return position;
    }

    private String firstDirectChildText(Element parent, String localName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.ELEMENT_NODE && localName.equals(child.getLocalName())) {
                return recursiveExtractText(child);
            }
        }
        return null;
    }

    private String localName(Element element) {
        return element.getLocalName() == null ? element.getTagName() : element.getLocalName();
    }

    private String recursiveExtractText(Node node) {
        if (node == null) return "";
        if (node.getNodeType() == Node.TEXT_NODE) {
            return node.getNodeValue().trim();
        }

        if (node.getNodeType() == Node.ELEMENT_NODE) {
            StringBuilder sb = new StringBuilder();
            NodeList children = node.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                String childText = recursiveExtractText(children.item(i));
                if (!childText.isEmpty()) {
                    if (!sb.isEmpty()) sb.append(" ");
                    sb.append(childText);
                }
            }
            return sb.toString().trim();
        }
        return "";
    }

    private String extractRichText(Node node) {
        StringBuilder text = new StringBuilder();
        appendRichText(node, text, false);
        return text.toString().strip();
    }

    private void appendRichText(Node node, StringBuilder text, boolean insideSpan) {
        if (node.getNodeType() == Node.TEXT_NODE) {
            if (insideSpan || !node.getNodeValue().isBlank()) text.append(node.getNodeValue());
            return;
        }
        if (!(node instanceof Element element)) return;
        String name = localName(element);
        if ("br".equals(name)) {
            text.append('\n');
            return;
        }
        boolean paragraph = "p".equals(name);
        if (paragraph && !text.isEmpty() && text.charAt(text.length() - 1) != '\n') text.append('\n');
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            appendRichText(children.item(i), text, insideSpan || "span".equals(name));
        }
        if (paragraph) text.append('\n');
    }

    private BigDecimal parseBigDecimal(String value, boolean strict) {
        if (value == null || value.isBlank()) {
            if (strict) throw new IllegalArgumentException("Leerer Zahlenwert im GAEB-Item.");
            return BigDecimal.ZERO;
        }
        if (strict) {
            try {
                return new BigDecimal(value.trim());
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Ungültiger Zahlenwert im GAEB-Item: " + value, ex);
            }
        }
        return PriceNumberParser.parse(value).orElseGet(() -> {
            return BigDecimal.ZERO;
        });
    }
}
package com.example.gaebviewer.application.gaeb;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads all non-empty tags of the areas OWN, CTR, Requester, Address and AwardInfo from a GAEB XML
 * and labels them with the documentation text of the corresponding element in the GAEB XSD.
 */
public final class GaebInfoTagReader {

    public record InfoEntry(String section, String label, String value) {
    }

    private static final String XSD_RESOURCE = "/xsd/GAEB_DA_XML_Lib_3.3_2021-05.xsd";
    private static final String XS_NS = XMLConstants.W3C_XML_SCHEMA_NS_URI;

    private static final Map<String, String> ROOT_TYPES = Map.of(
            "OWN", "tgOWN",
            "CTR", "tgCTR",
            "Requester", "tgRequester",
            "Address", "tgAddress",
            "AwardInfo", "tgAwardInfo");

    private record ElementDef(String doc, String type) {
    }

    private record TypeDef(String doc, Map<String, ElementDef> elements) {
    }

    private static volatile Map<String, TypeDef> typeCache;

    private GaebInfoTagReader() {
    }

    public static List<InfoEntry> read(byte[] xml) {
        List<InfoEntry> entries = new ArrayList<>();
        try {
            Map<String, TypeDef> types = types();
            DocumentBuilder builder = newBuilder();
            Document doc = builder.parse(new ByteArrayInputStream(xml));
            collectRoots(doc.getDocumentElement(), types, entries);
        } catch (Exception e) {
            throw new IllegalStateException("GAEB-Informationen konnten nicht gelesen werden: " + e.getMessage(), e);
        }
        return entries;
    }

    private static void collectRoots(Element element, Map<String, TypeDef> types, List<InfoEntry> out) {
        String name = localName(element);
        String type = ROOT_TYPES.get(name);
        if (type != null) {
            TypeDef def = types.get(type);
            String section = def != null && def.doc() != null ? def.doc() : name;
            collect(element, type, List.of(), section, types, out);
            return;
        }
        for (Element child : childElements(element)) {
            collectRoots(child, types, out);
        }
    }

    private static void collect(Element element, String typeName, List<String> path, String section,
                                Map<String, TypeDef> types, List<InfoEntry> out) {
        TypeDef typeDef = typeName == null ? null : types.get(typeName);
        for (Element child : childElements(element)) {
            String name = localName(child);
            ElementDef def = typeDef == null ? null : typeDef.elements().get(name);
            String label = def != null && def.doc() != null && !def.doc().isBlank() ? def.doc() : name;
            List<String> childPath = new ArrayList<>(path);
            childPath.add(label);
            if (childElements(child).isEmpty()) {
                String text = child.getTextContent() == null ? "" : child.getTextContent().strip();
                if (!text.isEmpty()) {
                    out.add(new InfoEntry(section, String.join(" › ", childPath), text));
                }
            } else {
                collect(child, def == null ? null : def.type(), childPath, section, types, out);
            }
        }
    }

    private static List<Element> childElements(Element parent) {
        List<Element> result = new ArrayList<>();
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e) {
                result.add(e);
            }
        }
        return result;
    }

    private static String localName(Element e) {
        return e.getLocalName() != null ? e.getLocalName() : e.getNodeName();
    }

    private static Map<String, TypeDef> types() throws Exception {
        Map<String, TypeDef> cached = typeCache;
        if (cached != null) {
            return cached;
        }
        Map<String, TypeDef> result = new LinkedHashMap<>();
        try (InputStream in = GaebInfoTagReader.class.getResourceAsStream(XSD_RESOURCE)) {
            if (in == null) {
                typeCache = result;
                return result;
            }
            Document xsd = newBuilder().parse(in);
            NodeList complexTypes = xsd.getElementsByTagNameNS(XS_NS, "complexType");
            for (int i = 0; i < complexTypes.getLength(); i++) {
                Element ct = (Element) complexTypes.item(i);
                String name = ct.getAttribute("name");
                if (name.isEmpty()) {
                    continue;
                }
                Map<String, ElementDef> elements = new LinkedHashMap<>();
                NodeList decls = ct.getElementsByTagNameNS(XS_NS, "element");
                for (int j = 0; j < decls.getLength(); j++) {
                    Element decl = (Element) decls.item(j);
                    String en = decl.getAttribute("name");
                    if (!en.isEmpty()) {
                        elements.putIfAbsent(en, new ElementDef(documentation(decl), decl.getAttribute("type")));
                    }
                }
                result.put(name, new TypeDef(documentation(ct), elements));
            }
        }
        typeCache = result;
        return result;
    }

    private static String documentation(Element parent) {
        for (Element child : childElements(parent)) {
            if ("annotation".equals(localName(child))) {
                NodeList docs = child.getElementsByTagNameNS(XS_NS, "documentation");
                if (docs.getLength() > 0) {
                    String text = docs.item(0).getTextContent();
                    return text == null ? null : text.strip();
                }
            }
        }
        return null;
    }

    private static DocumentBuilder newBuilder() throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return dbf.newDocumentBuilder();
    }
}

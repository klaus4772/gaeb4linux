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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads and updates the project settings sections in GAEB XML, using XSD documentation for labels.
 */
public final class GaebInfoTagReader {

    public record InfoEntry(String section, String label, String value, String path) {
    }

    public record XmlRecord(String path, String parentPath, Map<String, String> values) {
    }

    public record ProjectField(String name, String description, String type, String value, String path,
                               boolean structured, List<String> options) {
    }

    private static final String XSD_RESOURCE = "/xsd/GAEB_DA_XML_Lib_3.3_2021-05.xsd";
    private static final String XS_NS = XMLConstants.W3C_XML_SCHEMA_NS_URI;

    private static final Map<String, String> ROOT_TYPES = Map.of(
            "PrjInfo", "tgPrjInfo",
            "Award", "tgAward",
            "Invoice", "tgInvoice",
            "Order", "tgOrder",
            "AddText", "tgAddText");
    private static final Map<String, String> SECTION_LABELS = Map.of(
            "PrjInfo", "Projektinformation",
            "Award", "Vergabe",
            "Invoice", "Rechnung",
            "Order", "Bestellung",
            "AddText", "Zusätzliche Information");
    private static final List<String> DIALOG_ELEMENTS = List.of(
            "COInfo", "CashDiscount", "InsAs", "Address", "Bank", "CtlgAssign");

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
            Element root = doc.getDocumentElement();
            collectRoots(root, "/" + localName(root) + "[1]", types, entries);
        } catch (Exception e) {
            throw new IllegalStateException("GAEB-Informationen konnten nicht gelesen werden: " + e.getMessage(), e);
        }
        return entries;
    }

    public static List<ProjectField> readProjectFields(byte[] xml) {
        try {
            Document doc = newBuilder().parse(new ByteArrayInputStream(xml));
            Element root = doc.getDocumentElement();
            Element project = firstChildElement(root, "PrjInfo");
            TypeDef definition = types().get("tgPrjInfo");
            if (definition == null) {
                throw new IllegalStateException("Die GAEB-Definition für PrjInfo wurde nicht gefunden.");
            }
            String projectPath = "/" + localName(root) + "[1]/PrjInfo[1]";
            List<ProjectField> result = new ArrayList<>();
            for (Map.Entry<String, ElementDef> item : definition.elements().entrySet()) {
                String name = item.getKey();
                ElementDef def = item.getValue();
                boolean structured = List.of("Descrip", "AddText", "CtlgAssign").contains(name);
                List<String> values = project == null ? List.of() : childElements(project).stream()
                        .filter(child -> name.equals(localName(child)))
                        .map(child -> projectFieldValue(child, name))
                        .toList();
                List<String> options = switch (def.type()) {
                    case "tgYesNo" -> List.of("Yes", "No");
                    case "tgYes" -> List.of("Yes");
                    case "tgUPFracDig" -> List.of("2", "3");
                    default -> List.of();
                };
                result.add(new ProjectField(name, def.doc(), def.type(), String.join("\n", values),
                        projectPath + "/" + name + "[1]", structured, options));
            }
            return result;
        } catch (Exception e) {
            throw new IllegalStateException("Projektinformationen konnten nicht gelesen werden: " + e.getMessage(), e);
        }
    }

    private static String projectFieldValue(Element element, String name) {
        if ("AddText".equals(name) || "CtlgAssign".equals(name)) {
            return childElements(element).stream()
                    .map(child -> localName(child) + ": " + child.getTextContent().strip())
                    .collect(java.util.stream.Collectors.joining("\n"));
        }
        return element.getTextContent().strip();
    }

    public static byte[] updateValues(byte[] xml, Map<String, String> values) {
        try {
            Document doc = newBuilder().parse(new ByteArrayInputStream(xml));
            for (Map.Entry<String, String> entry : values.entrySet()) {
                String projectPrefix = "/" + localName(doc.getDocumentElement()) + "[1]/PrjInfo[1]/";
                String projectSegment = entry.getKey().startsWith(projectPrefix)
                        ? entry.getKey().substring(projectPrefix.length()) : null;
                if (projectSegment != null && !projectSegment.contains("/")) {
                    String[] segment = parsePathSegment(projectSegment);
                    ElementDef definition = types().get("tgPrjInfo").elements().get(segment[0]);
                    if (definition == null || !"1".equals(segment[1])
                            || List.of("Descrip", "AddText", "CtlgAssign").contains(segment[0])) {
                        throw new IllegalArgumentException("Ungültiges Projektfeld: " + entry.getKey());
                    }
                    Element project = firstChildElement(doc.getDocumentElement(), "PrjInfo");
                    String value = entry.getValue() == null ? "" : entry.getValue();
                    if (project == null && !value.isBlank()) {
                        project = ensureChild(doc, doc.getDocumentElement(), "PrjInfo");
                    }
                    if (project != null) {
                        Element field = firstChildElement(project, segment[0]);
                        if (value.isBlank()) {
                            if (field != null) {
                                project.removeChild(field);
                            }
                        } else {
                            putText(doc, project, segment[0], value);
                        }
                    }
                    continue;
                }
                String value = entry.getValue() == null ? "" : entry.getValue();
                Element element = resolvePathForUpdate(doc, entry.getKey(), !value.isBlank());
                if (element == null) {
                    continue;
                }
                if (!childElements(element).isEmpty()) {
                    throw new IllegalArgumentException("Nur einfache GAEB-Tags können bearbeitet werden: "
                            + entry.getKey());
                }
                element.setTextContent(value);
            }
            return serialize(doc);
        } catch (Exception e) {
            throw new IllegalArgumentException("GAEB-Einstellungen konnten nicht gespeichert werden: "
                    + e.getMessage(), e);
        }
    }

    public static byte[] initializeNewProject(byte[] xml, Map<String, String> projectValues,
                                                          Map<String, String> awardValues) {
                    try {
                        Document doc = newBuilder().parse(new ByteArrayInputStream(xml));
                        Element root = doc.getDocumentElement();
                        if (root.getNamespaceURI() == null) {
                            Element namespacedRoot = doc.createElementNS(
                                    "http://www.gaeb.de/GAEB_DA_XML/DA81/3.3", qualifiedName(root, "GAEB"));
                            while (root.hasAttributes()) {
                                var attribute = root.getAttributes().item(0);
                                if (!XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attribute.getNamespaceURI())) {
                                    namespacedRoot.setAttributeNode((org.w3c.dom.Attr) attribute.cloneNode(true));
                                }
                                root.removeAttributeNode((org.w3c.dom.Attr) attribute);
                            }
                            while (root.hasChildNodes()) {
                                namespacedRoot.appendChild(root.getFirstChild());
                            }
                            doc.replaceChild(namespacedRoot, root);
                            root = namespacedRoot;
                        }
                        Element gaebInfo = ensureChild(doc, root, "GAEBInfo");
                        putText(doc, gaebInfo, "Version", "3.3");
                        putText(doc, gaebInfo, "VersDate", "2021-05");
                        putText(doc, gaebInfo, "Date", LocalDate.now().toString());
                        Element project = ensureChild(doc, root, "PrjInfo");
                        projectValues.forEach((name, value) -> putText(doc, project, name, value));
                        Element award = ensureChild(doc, root, "Award");
                        putText(doc, award, "DP", "81");
                        Element awardInfo = ensureChild(doc, award, "AwardInfo");
                        awardValues.forEach((name, value) -> putText(doc, awardInfo, name, value));
                        ensureChild(doc, award, "OWN");
                        ensureChild(doc, award, "Requester");
                        ensureChild(doc, award, "CTR");
                        ensureChild(doc, award, "CnstSite");
                        return serialize(doc);
                    } catch (Exception e) {
                        throw new IllegalArgumentException("Neues GAEB-Projekt konnte nicht initialisiert werden: "
                                + e.getMessage(), e);
                    }
                }

    private static Element ensureChild(Document doc, Element parent, String name) {
                    Element existing = firstChildElement(parent, name);
                    if (existing != null) {
                        return existing;
                    }
                    Element created = doc.createElementNS(parent.getNamespaceURI(), qualifiedName(parent, name));
                    if ("GAEB".equals(localName(parent))) {
                        List<String> order = List.of("GAEBInfo", "PrjInfo", "Award", "Invoice", "Order", "AddText");
                        int index = order.indexOf(name);
                        for (Element sibling : childElements(parent)) {
                            int siblingIndex = order.indexOf(localName(sibling));
                            if (index >= 0 && siblingIndex > index) {
                                parent.insertBefore(created, sibling);
                                return created;
                            }
                        }
                    }
                    if ("Award".equals(localName(parent))) {
                        insertBySchemaOrder(parent, created);
                    } else {
                        parent.appendChild(created);
                    }
                    return created;
                }

    private static void putText(Document doc, Element parent, String name, String value) {
                    if (value == null || value.isBlank()) {
                        return;
                    }
                    Element field = firstChildElement(parent, name);
                    if (field == null) {
                        field = doc.createElementNS(parent.getNamespaceURI(), qualifiedName(parent, name));
                        insertBySchemaOrder(parent, field);
                    }
                    field.setTextContent(value.trim());
                }

    public static List<XmlRecord> readRecords(byte[] xml, String elementName) {
                    try {
                        Document doc = newBuilder().parse(new ByteArrayInputStream(xml));
                        List<XmlRecord> records = new ArrayList<>();
                        collectRecords(doc.getDocumentElement(), "/" + localName(doc.getDocumentElement()) + "[1]",
                                elementName, records);
                        return records;
                    } catch (Exception e) {
                        throw new IllegalStateException("GAEB-Datensätze konnten nicht gelesen werden: "
                                + e.getMessage(), e);
                    }
                }

    public static byte[] createRecord(byte[] xml, String parentPath, String elementName,
                                                  Map<String, String> values) {
                    try {
                        Document doc = newBuilder().parse(new ByteArrayInputStream(xml));
                        Element parent = resolvePath(doc, parentPath);
                        Element record = doc.createElementNS(parent.getNamespaceURI(), qualifiedName(parent, elementName));
                        appendRecordFields(doc, record, values);
                        insertBySchemaOrder(parent, record);
                        return serialize(doc);
                    } catch (Exception e) {
                        throw new IllegalArgumentException("GAEB-Datensatz konnte nicht angelegt werden: "
                                + e.getMessage(), e);
                    }
                }

    public static byte[] updateRecord(byte[] xml, String recordPath, Map<String, String> values) {
                    try {
                        Document doc = newBuilder().parse(new ByteArrayInputStream(xml));
                        Element record = resolvePath(doc, recordPath);
                        if ("CashDiscount".equals(localName(record))) {
                            String choice = values.containsKey("CashDiscDate") ? "CashDiscDays" : "CashDiscDate";
                            Element oldChoice = firstChildElement(record, choice);
                            if (oldChoice != null) {
                                record.removeChild(oldChoice);
                            }
                        }
                        for (Map.Entry<String, String> value : values.entrySet()) {
                            if (value.getKey().startsWith("@")) {
                                record.setAttribute(value.getKey().substring(1), value.getValue());
                                continue;
                            }
                            String[] field = value.getKey().split("@", 2);
                            Element child = firstChildElement(record, field[0]);
                            if (field.length == 1 && (value.getValue() == null || value.getValue().isBlank())
                                    && !values.keySet().stream().anyMatch(key -> key.startsWith(field[0] + "@"))) {
                                if (child != null) {
                                    record.removeChild(child);
                                }
                                continue;
                            }
                            if (child == null) {
                                child = doc.createElementNS(record.getNamespaceURI(), qualifiedName(record, field[0]));
                                insertBySchemaOrder(record, child);
                            }
                            if (!childElements(child).isEmpty()) {
                                throw new IllegalArgumentException("Es können nur einfache Felder geändert werden: "
                                        + value.getKey());
                            }
                            if (field.length == 2) {
                                child.setAttribute(field[1], value.getValue());
                            } else {
                                child.setTextContent(value.getValue() == null ? "" : value.getValue());
                            }
                        }
                        return serialize(doc);
                    } catch (Exception e) {
                        throw new IllegalArgumentException("GAEB-Datensatz konnte nicht gespeichert werden: "
                                + e.getMessage(), e);
                    }
                }

    public static byte[] deleteRecord(byte[] xml, String recordPath) {
                    try {
                        Document doc = newBuilder().parse(new ByteArrayInputStream(xml));
                        Element record = resolvePath(doc, recordPath);
                        record.getParentNode().removeChild(record);
                        return serialize(doc);
                    } catch (Exception e) {
                        throw new IllegalArgumentException("GAEB-Datensatz konnte nicht gelöscht werden: "
                                + e.getMessage(), e);
                    }
                }

    public static List<XmlRecord> readContainerContexts(byte[] xml, String elementName) {
                    try {
                        Document doc = newBuilder().parse(new ByteArrayInputStream(xml));
                        List<XmlRecord> contexts = new ArrayList<>();
                        collectContexts(doc.getDocumentElement(), "/" + localName(doc.getDocumentElement()) + "[1]",
                                elementName, contexts);
                        return contexts;
                    } catch (Exception e) {
                        throw new IllegalStateException("GAEB-Bereiche konnten nicht gelesen werden: "
                                + e.getMessage(), e);
                    }
                }

    private static void collectRecords(Element element, String path, String elementName,
                                                   List<XmlRecord> out) {
                    for (Element child : childElements(element)) {
                        String childPath = appendPath(path, child);
                        if (elementName.equals(localName(child))) {
                            Map<String, String> values = new LinkedHashMap<>();
                            for (Element field : childElements(child)) {
                                if (childElements(field).isEmpty()) {
                                    values.put(localName(field), field.getTextContent().strip());
                                    if (field.hasAttribute("TypeOfDays")) {
                                        values.put(localName(field) + "@TypeOfDays", field.getAttribute("TypeOfDays"));
                                    }
                                    if (field.hasAttribute("Days")) {
                                        values.put(localName(field) + "@Days", field.getAttribute("Days"));
                                    }
                                }
                            }
                            if (child.hasAttribute("TypeOfDays")) {
                                values.put("@TypeOfDays", child.getAttribute("TypeOfDays"));
                            }
                            out.add(new XmlRecord(childPath, path, Collections.unmodifiableMap(values)));
                        } else {
                            collectRecords(child, childPath, elementName, out);
                        }
                    }
                }

    private static void collectContexts(Element element, String path, String elementName,
                                                    List<XmlRecord> out) {
                    for (Element child : childElements(element)) {
                        String childPath = appendPath(path, child);
                        if (elementName.equals(localName(child))) {
                            out.add(new XmlRecord(childPath, path, Map.of()));
                        }
                        collectContexts(child, childPath, elementName, out);
                    }
                }

    private static void appendRecordFields(Document doc, Element record, Map<String, String> values) {
                    for (Map.Entry<String, String> value : values.entrySet()) {
                        String[] fieldDef = value.getKey().split("@", 2);
                        if (fieldDef[0].startsWith("@")) {
                            record.setAttribute(fieldDef[0].substring(1), value.getValue());
                            continue;
                        }
                        if (fieldDef.length == 1 && (value.getValue() == null || value.getValue().isBlank())
                                && !values.keySet().stream().anyMatch(key -> key.startsWith(fieldDef[0] + "@"))) {
                            continue;
                        }
                        Element field = firstChildElement(record, fieldDef[0]);
                        if (field == null) {
                            field = doc.createElementNS(record.getNamespaceURI(), qualifiedName(record, fieldDef[0]));
                            insertBySchemaOrder(record, field);
                        }
                        if (fieldDef.length == 2) {
                            field.setAttribute(fieldDef[1], value.getValue());
                        } else {
                            field.setTextContent(value.getValue() == null ? "" : value.getValue());
                        }
                    }
                }

    private static void insertBySchemaOrder(Element parent, Element added) {
                    List<String> order = schemaOrder(localName(parent));
                    if (order.isEmpty()) {
                        parent.appendChild(added);
                        return;
                    }
                    int addedIndex = order.indexOf(localName(added));
                    if (addedIndex < 0) {
                        parent.appendChild(added);
                        return;
                    }
                    for (Element sibling : childElements(parent)) {
                        int siblingIndex = order.indexOf(localName(sibling));
                        if (siblingIndex > addedIndex) {
                            parent.insertBefore(added, sibling);
                            return;
                        }
                    }
                    parent.appendChild(added);
                }

    private static List<String> schemaOrder(String parent) {
                    return switch (parent) {
                        case "Award" -> List.of("DP", "AwardInfo", "IndivAgrInfo", "OWN", "Requester", "CTR",
                                "CnstSite", "NotifSite", "AddText", "BoQ", "WgChange");
                        case "AwardInfo" -> List.of("BoQID", "Cat", "SpecialType", "Cur", "CurLbl", "BidDate",
                                "OpenDate", "OpenTime", "EvalEnd", "SubmLoc", "CnstStart", "CnstEnd", "ContrNo",
                                "ContrDate", "AcceptType", "AcceptDate", "WarrDur", "WarrUnit", "WarrEnd",
                                "PerformPcnt", "WarrantPcnt", "COInfo", "MaintInfo", "MastAgrInfo", "CashDiscount",
                                "CtlgAssign");
                        case "CTR" -> List.of("Address", "DPNo", "AwardNo", "AcctsPayNo", "BidderNo", "CntryType",
                                "CntryName", "SectorType", "PrefBidType", "SCType", "InsAs", "AddText");
                        case "OWN" -> List.of("Address", "DPNo", "AwardNo", "AcctRecNo", "CntryType", "CntryName",
                                "AddText");
                        case "Requester" -> List.of("Address", "RequestIDNo", "RequestName", "AddText");
                        case "CnstSite" -> List.of("Address", "CnstSiteIDNo", "CnstSiteName", "AddText");
                        case "Address" -> List.of("Name1", "Name2", "Name3", "Name4", "Street", "PCode", "City",
                                "Country", "ILN", "CtlgAssign", "Contact", "Phone", "Fax", "Email", "VATID", "Bank");
                        case "PrjInfo" -> List.of("NamePrj", "PrjID", "LblPrj", "Descrip", "Cur", "CurLbl",
                                "BidCommPerm", "AlterBidPerm", "AddText", "UPFracDig", "CtlgAssign");
                        case "COInfo" -> List.of("CONo", "COPhase", "COStatus", "COInit", "COReas", "RefBoQCOInfo",
                                "CODate");
                        case "CashDiscount" -> List.of("CashDiscDays", "CashDiscDate", "DiscountPcnt");
                        case "InsAs" -> List.of("InsAsName", "InsAsDate", "InsAsNo");
                        case "Bank" -> List.of("LblBank", "BRNo", "AcctNo", "BIC", "IBAN");
                        case "CtlgAssign" -> List.of("CtlgID", "CtlgCode", "Quantity");
                        default -> List.of();
                    };
                }

    private static Element firstChildElement(Element parent, String name) {
                    for (Element child : childElements(parent)) {
                        if (name.equals(localName(child))) {
                            return child;
                        }
                    }
                    return null;
                }

    private static String qualifiedName(Element parent, String local) {
                    String prefix = parent.getPrefix();
                    return prefix == null || prefix.isBlank() ? local : prefix + ":" + local;
                }

    private static byte[] serialize(Document doc) throws Exception {
                    var transformerFactory = javax.xml.transform.TransformerFactory.newInstance();
                    transformerFactory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
                    transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                    transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
                    var transformer = transformerFactory.newTransformer();
                    transformer.setOutputProperty(javax.xml.transform.OutputKeys.ENCODING, "UTF-8");
                    transformer.setOutputProperty(javax.xml.transform.OutputKeys.INDENT, "yes");
                    var output = new java.io.ByteArrayOutputStream();
                    transformer.transform(new javax.xml.transform.dom.DOMSource(doc),
                            new javax.xml.transform.stream.StreamResult(output));
                    return output.toByteArray();
                }

    private static Element resolvePath(Document doc, String path) {
        String[] parts = path.split("/");
        Element current = doc.getDocumentElement();
        if (parts.length < 2 || !matchesPathSegment(current, parts[1])) {
            throw new IllegalArgumentException("GAEB-Feld wurde nicht gefunden: " + path);
        }
        for (int i = 2; i < parts.length; i++) {
            String[] segment = parsePathSegment(parts[i]);
            int wantedIndex = Integer.parseInt(segment[1]);
            int foundIndex = 0;
            Element next = null;
            for (Element child : childElements(current)) {
                if (segment[0].equals(localName(child)) && ++foundIndex == wantedIndex) {
                    next = child;
                    break;
                }
            }
            if (next == null) {
                throw new IllegalArgumentException("GAEB-Feld wurde nicht gefunden: " + path);
            }
            current = next;
        }
        return current;
    }

    private static Element resolvePathForUpdate(Document doc, String path, boolean createIfMissing) {
        String[] parts = path.split("/");
        Element current = doc.getDocumentElement();
        if (parts.length < 2 || !matchesPathSegment(current, parts[1])) {
            throw new IllegalArgumentException("GAEB-Feld wurde nicht gefunden: " + path);
        }
        for (int i = 2; i < parts.length; i++) {
            String[] segment = parsePathSegment(parts[i]);
            int wantedIndex = Integer.parseInt(segment[1]);
            int foundIndex = 0;
            Element next = null;
            for (Element child : childElements(current)) {
                if (segment[0].equals(localName(child)) && ++foundIndex == wantedIndex) {
                    next = child;
                    break;
                }
            }
            if (next == null) {
                if (!createIfMissing) {
                    return null;
                }
                if (wantedIndex != 1) {
                    throw new IllegalArgumentException("GAEB-Feld wurde nicht gefunden: " + path);
                }
                next = doc.createElementNS(current.getNamespaceURI(), qualifiedName(current, segment[0]));
                insertBySchemaOrder(current, next);
            }
            current = next;
        }
        return current;
    }

    private static boolean matchesPathSegment(Element element, String segment) {
        String[] parsed = parsePathSegment(segment);
        return "1".equals(parsed[1]) && parsed[0].equals(localName(element));
    }

    private static String[] parsePathSegment(String segment) {
        int bracket = segment.lastIndexOf('[');
        if (bracket < 1 || !segment.endsWith("]")) {
            throw new IllegalArgumentException("Ungültiger GAEB-Feldpfad: " + segment);
        }
        return new String[]{segment.substring(0, bracket),
                segment.substring(bracket + 1, segment.length() - 1)};
    }

    private static void collectRoots(Element element, String path, Map<String, TypeDef> types,
                                     List<InfoEntry> out) {
        String name = localName(element);
        String type = ROOT_TYPES.get(name);
        if (type != null) {
            collect(element, path, type, List.of(), SECTION_LABELS.get(name), types, out);
            return;
        }
        for (Element child : childElements(element)) {
            collectRoots(child, appendPath(path, child), types, out);
        }
    }

    private static void collect(Element element, String elementPath, String typeName,
                                List<String> path, String section,
                                Map<String, TypeDef> types, List<InfoEntry> out) {
        TypeDef typeDef = typeName == null ? null : types.get(typeName);
        for (Element child : childElements(element)) {
            String name = localName(child);
            if (DIALOG_ELEMENTS.contains(name)) {
                continue;
            }
            ElementDef def = typeDef == null ? null : typeDef.elements().get(name);
            String label = def != null && def.doc() != null && !def.doc().isBlank() ? def.doc() : name;
            List<String> childPath = new ArrayList<>(path);
            childPath.add(label);
            String childElementPath = appendPath(elementPath, child);
            if (childElements(child).isEmpty()) {
                String text = child.getTextContent() == null ? "" : child.getTextContent().strip();
                if (!text.isEmpty()) {
                    out.add(new InfoEntry(section, String.join(" › ", childPath), text, childElementPath));
                }
            } else {
                collect(child, childElementPath, def == null ? null : def.type(), childPath, section, types, out);
            }
        }
    }

    private static String appendPath(String parentPath, Element child) {
        String name = localName(child);
        int index = 0;
        for (Element sibling : childElements((Element) child.getParentNode())) {
            if (name.equals(localName(sibling))) {
                index++;
            }
            if (sibling == child) {
                break;
            }
        }
        return parentPath + "/" + name + "[" + index + "]";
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

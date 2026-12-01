package com.example.gaebviewer.application.gaeb;

import com.example.gaebviewer.domain.GaebAreaData;
import com.example.gaebviewer.domain.GaebPosition;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GaebAreaSchemaTest {
    @Test
    void createdStagesAndSupportedAreasConformToExchangePhaseSchemas() throws Exception {
        GaebExportService service = new GaebExportService(new GaebFormatConverter());
        for (int phase : List.of(80, 81, 82, 83, 84, 85, 86, 87)) {
            String namespace = "http://www.gaeb.de/GAEB_DA_XML/DA" + phase + "/3.3";
            String input = "<GAEB xmlns=\"" + namespace + "\"><BoQ><BoQInfo/>"
                    + "<BoQBody/></BoQ></GAEB>";
            byte[] xml = service.addHierarchyLevel(input.getBytes(StandardCharsets.UTF_8), "Test", 14, true);
            Schema schema = fragmentSchema(phase);
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            validate(schema, factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml)), "BoQBkdn");
            if (phase == 83 || phase == 84) {
                continue;
            }
            GaebPosition area = new GaebPosition();
            area.setNumber("123");
            area.setHierarchyStage(true);
            area.setShortText("Zeile eins\nZeile zwei\n\nAbsatz");
            area.setAreaData(phase == 85 ? new GaebAreaData(0, null, null, null, null, null)
                    : new GaebAreaData(999, "ObjToRecj", 999, 9, false, null));
            service.validateAreaExport(List.of(area), GaebSchemaVersion.valueOf("DA" + phase));
            Document result = factory.newDocumentBuilder().parse(new ByteArrayInputStream(
                    service.exportCurrentState(xml, List.of(area))));
            validate(schema, result, "BoQCtgy");
        }
    }

    @Test
    void rejectsInvalidXmlCharactersAndOversizedAreaTotals() {
        GaebExportService service = new GaebExportService(new GaebFormatConverter());
        byte[] xml = "<GAEB/>".getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> service.addHierarchyLevel(xml, "Test\u0001", 2, false));
        assertThrows(IllegalArgumentException.class, () -> GaebTextValidation.requireAreaLabel("Text\u0000"));
        assertThrows(IllegalArgumentException.class, () -> GaebTextValidation.requireAreaLabel("Text\tTab"));
        GaebPosition area = new GaebPosition();
        area.setNumber("1");
        area.setHierarchyStage(true);
        area.setShortText("Bereich");
        area.setAreaData(new GaebAreaData(0, null, null, null, null, null));
        GaebPosition item = new GaebPosition();
        item.setNumber("1.1");
        item.setQuantity(BigDecimal.ONE);
        item.setUnitPrice(new BigDecimal("10000000000000"));
        assertThrows(IllegalArgumentException.class,
                () -> service.validateAreaExport(List.of(area, item), GaebSchemaVersion.DA81));
        assertThrows(IllegalArgumentException.class, () -> service.exportCurrentState(xml, List.of(area, item)));
        item.setUnitPrice(new BigDecimal("9999999999999"));
        assertDoesNotThrow(() -> service.validateAreaExport(List.of(area, item), GaebSchemaVersion.DA81));
        item.setUnitPrice(new BigDecimal("999999999999.99"));
        assertThrows(IllegalArgumentException.class,
                () -> service.validateAreaExport(List.of(area, item), GaebSchemaVersion.DA81));
        area.setAreaData(new GaebAreaData(1000, "Filed", null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> service.exportCurrentState(xml, List.of(area)));
    }

    @Test
    void insertsBodyBeforeExistingTotals() throws Exception {
        String xml = """
                <GAEB xmlns="http://www.gaeb.de/GAEB_DA_XML/DA81/3.3"><BoQ><BoQBody>
                <BoQCtgy ID="parent" RNoPart="1"><LblTx><p><span>Bereich</span></p></LblTx>
                <Totals><Total>0.00</Total></Totals></BoQCtgy></BoQBody></BoQ></GAEB>
                """;
        GaebPosition parent = new GaebPosition();
        parent.setNumber("1");
        parent.setOriginalNumber("1");
        parent.setHierarchyStage(true);
        parent.setShortText("Bereich");
        GaebPosition child = new GaebPosition();
        child.setNumber("1.2");
        child.setHierarchyStage(true);
        child.setShortText("Unterbereich");
        child.setAreaData(new GaebAreaData(0, null, null, null, null, null));
        byte[] result = new GaebExportService(new GaebFormatConverter())
                .exportCurrentState(xml.getBytes(StandardCharsets.UTF_8), List.of(parent, child));
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        validate(fragmentSchema(81), factory.newDocumentBuilder().parse(new ByteArrayInputStream(result)), "BoQCtgy");
    }

    private Schema fragmentSchema(int phase) throws Exception {
        String path = "/xsd/GAEB_DA_XML_" + phase + "_3.3_2021-05.xsd";
        var schemaResource = getClass().getResource(path);
        assertNotNull(schemaResource, path);
        String namespace = "http://www.gaeb.de/GAEB_DA_XML/DA" + phase + "/3.3";
        String wrapper = """
                <xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema"
                    xmlns:g="%s" targetNamespace="%s" elementFormDefault="qualified">
                  <xs:include schemaLocation="%s"/>
                  <xs:element name="BoQBkdn" type="g:tgBoQBkdn"/>
                  <xs:element name="BoQCtgy" type="g:tgBoQCtgy"/>
                </xs:schema>
                """.formatted(namespace, namespace, schemaResource.toExternalForm());
        return SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
                .newSchema(new StreamSource(new StringReader(wrapper)));
    }

    private void validate(Schema schema, Document document, String name) throws Exception {
        Element element = (Element) document.getElementsByTagNameNS("*", name).item(0);
        assertNotNull(element, name);
        schema.newValidator().validate(new DOMSource(element));
    }
}

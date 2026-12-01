package com.example.gaebviewer.application.gaeb;

import com.example.gaebviewer.domain.GaebPosition;
import com.example.gaebviewer.domain.GaebAreaData;
import com.example.gaebviewer.domain.GaebTextComplement;
import com.example.gaebviewer.infrastructure.gaeb.GaebXmlParser;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GaebExportServiceTest {

    @Test
    void findsAlternativesOnlyForActiveImportedAreasAndItems() {
        String xml = """
                <GAEB><BoQ><BoQBody>
                <BoQCtgy RNoPart="01"><ALNBGroupNo>7</ALNBGroupNo><ALNBSerNo>0</ALNBSerNo>
                  <BoQBody><Itemlist><Item RNoPart="1">
                    <ALNGroupNo>7</ALNGroupNo><ALNSerNo>1</ALNSerNo>
                  </Item></Itemlist></BoQBody>
                </BoQCtgy>
                <BoQCtgy RNoPart="02"><ALNBGroupNo>7</ALNBGroupNo><ALNBSerNo>2</ALNBSerNo></BoQCtgy>
                </BoQBody></BoQ></GAEB>
                """;
        var service = new GaebExportService(new GaebFormatConverter());
        var result = service.readAlternativeNumbers(xml.getBytes(StandardCharsets.UTF_8), Set.of("01", "01.1"));
        assertEquals(Set.of(0, 1), result.get(7));
    }

    @Test
    void exportsAreaMetadataTextAndTotalsAndRejectsUnsupportedFormats() {
        GaebExportService service = new GaebExportService(new GaebFormatConverter());
        GaebPosition area = new GaebPosition();
        area.setNumber("01");
        area.setHierarchyStage(true);
        area.setShortText("Zeile 1\nZeile 2\n\nAbsatz");
        area.setAreaData(new GaebAreaData(5, "Filed", 10, 2, true, null));
        GaebPosition item = new GaebPosition();
        item.setNumber("01.1");
        item.setQuantity(new BigDecimal("2"));
        item.setUnitPrice(new BigDecimal("4"));
        service.validateAreaExport(List.of(area, item), GaebSchemaVersion.DA81);
        String xml = new String(service.exportCurrentState("<GAEB/>".getBytes(StandardCharsets.UTF_8),
                List.of(area, item)), StandardCharsets.UTF_8);
        assertTrue(xml.contains("<CONo>5</CONo>"));
        assertTrue(xml.contains("<COStatus>Filed</COStatus>"));
        assertTrue(xml.contains("<ALNBGroupNo>10</ALNBGroupNo>"));
        assertTrue(xml.contains("<ALNBSerNo>2</ALNBSerNo>"));
        assertTrue(xml.contains("<Accepted>AltAccept</Accepted>"));
        assertTrue(xml.contains("<br"));
        assertTrue(xml.contains("<Total>8.00</Total>"));
        assertThrows(IllegalArgumentException.class,
                () -> service.validateAreaExport(List.of(area), GaebSchemaVersion.DA83));
        area.setAreaData(new GaebAreaData(0, null, null, null, null, BigDecimal.TEN));
        assertThrows(IllegalArgumentException.class,
                () -> service.validateAreaExport(List.of(area), GaebSchemaVersion.DA81));
    }

    @Test
    void editsAndDeletesOnlyTheSelectedBreakdownInExport() {
        GaebExportService service = new GaebExportService(new GaebFormatConverter());
        String xml = """
                <GAEB xmlns="http://www.gaeb.de/GAEB_DA_XML/DA83/3.3"><BoQ><BoQInfo>
                <BoQBkdn><Type>Lot</Type><Length>2</Length><Num>No</Num></BoQBkdn>
                <BoQBkdn><Type>BoQLevel</Type><LblBoQBkdn>Alt</LblBoQBkdn><Length>2</Length><Num>No</Num><Alignment>Left</Alignment></BoQBkdn>
                <BoQBkdn><Type>BoQLevel</Type><LblBoQBkdn>Entfernen</LblBoQBkdn><Length>3</Length><Num>No</Num></BoQBkdn>
                <BoQBkdn><Type>Item</Type><Length>4</Length><Num>Yes</Num></BoQBkdn>
                </BoQInfo><BoQBody/></BoQ></GAEB>
                """;
        byte[] updated = service.updateHierarchyLevel(xml.getBytes(StandardCharsets.UTF_8), 2, "Neu", 4, true);
        updated = service.deleteHierarchyLevel(updated, 3);
        String exported = new String(service.exportCurrentState(updated, List.of()), StandardCharsets.UTF_8);
        assertTrue(exported.contains("<LblBoQBkdn>Neu</LblBoQBkdn>"));
        assertTrue(exported.contains("<Alignment>Left</Alignment>"));
        assertTrue(exported.contains("<Type>Lot</Type>"));
        assertTrue(exported.contains("<Type>Item</Type>"));
        assertTrue(!exported.contains("Entfernen"));
        assertEquals(List.of(new GaebHierarchyLevel(2, "Neu", 4, true)),
                service.readHierarchyLevels(exported.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void exportsNewBreakdownWithoutCreatingItemsOrGroups() {
        GaebExportService service = new GaebExportService(new GaebFormatConverter());
        String xml = """
                <GAEB xmlns="http://www.gaeb.de/GAEB_DA_XML/DA83/3.3">
                  <BoQ><BoQInfo><BoQBkdn><Type>Item</Type><Length>4</Length><Num>Yes</Num></BoQBkdn>
                  <Totals/></BoQInfo><BoQBody/></BoQ>
                </GAEB>
                """;
        byte[] working = service.addHierarchyLevel(xml.getBytes(StandardCharsets.UTF_8), "LV-Hierarchie 2", 2, false);
        String exported = new String(service.exportCurrentState(working, List.of()), StandardCharsets.UTF_8);

        assertTrue(exported.contains("<Type>BoQLevel</Type>"));
        assertTrue(exported.contains("<LblBoQBkdn>LV-Hierarchie 2</LblBoQBkdn>"));
        assertTrue(exported.contains("<Length>2</Length>"));
        assertTrue(exported.contains("<Num>No</Num>"));
        assertTrue(exported.indexOf("LV-Hierarchie 2") < exported.indexOf("<Type>Item</Type>"));
        assertTrue(!exported.contains("<BoQCtgy"));
        assertTrue(!exported.contains("<Item "));
    }

    @Test
    void exportsNumericBreakdownAsYes() {
        GaebExportService service = new GaebExportService(new GaebFormatConverter());
        byte[] working = service.addHierarchyLevel("<GAEB/>".getBytes(StandardCharsets.UTF_8), "Numerisch", 2, true);
        String exported = new String(service.exportCurrentState(working, List.of()), StandardCharsets.UTF_8);
        assertTrue(exported.matches("(?s).*<LblBoQBkdn>Numerisch</LblBoQBkdn>\\s*"
                + "<Length>2</Length>\\s*<Num>Yes</Num>.*"));
    }

    @Test
    void exportsEditsNewPositionsDeletionsAndRenumberingFromCurrentState() {
        GaebExportService service = new GaebExportService(new GaebFormatConverter());
        String xml = """
                <GAEB xmlns="http://www.gaeb.de/GAEB_DA_XML/DA83/3.3">
                  <BoQ><BoQBody><BoQCtgy RNoPart="1">
                    <LblTx>Kapitel</LblTx>
                    <BoQBody><Itemlist>
                      <Item RNoPart="1"><Qty>1</Qty><QU>m</QU><Description><CompleteText><DetailTxt><Text><p>Alt</p></Text></DetailTxt><OutlineText><OutlTxt><TextOutlTxt><p>Kurz alt</p></TextOutlTxt></OutlTxt></OutlineText></CompleteText></Description><UP>2</UP><TP>2</TP></Item>
                      <Item RNoPart="2"><Qty>3</Qty><QU>m</QU><Description><CompleteText><DetailTxt><Text><p>Zu löschen</p></Text></DetailTxt></CompleteText></Description></Item>
                    </Itemlist></BoQBody>
                  </BoQCtgy></BoQBody></BoQ>
                </GAEB>
                """;

        GaebPosition category = new GaebPosition();
        category.setOriginalNumber("1");
        category.setNumber("1");
        category.setShortText("Kapitel");
        category.setHierarchyStage(true);

        GaebPosition edited = new GaebPosition();
        edited.setOriginalNumber("1.1");
        edited.setNumber("1.5");
        edited.setQuantity(new BigDecimal("4"));
        edited.setUnit("Stk");
        edited.setShortText("Neuer Kurztext");
        edited.setLongText("Neuer Langtext");
        edited.setUnitPrice(new BigDecimal("12.5"));

        GaebPosition added = new GaebPosition();
        added.setNumber("1.6");
        added.setQuantity(new BigDecimal("2"));
        added.setUnit("m");
        added.setShortText("Neue Position");
        added.setLongText("Neu erfasst");
        added.setUnitPrice(new BigDecimal("5"));
        GaebTextComplement addedComplement = new GaebTextComplement();
        addedComplement.setMarkLabel("52");
        addedComplement.setCaption("Produkt");
        addedComplement.setBody("Typ X");
        addedComplement.setRequired(true);
        added.setBidderTextComplements(List.of(addedComplement));

        GaebPosition addedUnderNewParent = new GaebPosition();
        addedUnderNewParent.setNumber("2.3");
        addedUnderNewParent.setQuantity(BigDecimal.ONE);
        addedUnderNewParent.setUnit("Stk");
        addedUnderNewParent.setShortText("Position in neuem Abschnitt");
        addedUnderNewParent.setLongText("Neuer Abschnitt");

        GaebPosition addedCategory = new GaebPosition();
        addedCategory.setNumber("2");
        addedCategory.setShortText("Neuer Bereich");
        addedCategory.setHierarchyStage(true);

        byte[] exported = service.exportCurrentState(
                xml.getBytes(StandardCharsets.UTF_8),
                List.of(addedCategory, category, edited, added, addedUnderNewParent));
        String exportedXml = new String(exported, StandardCharsets.UTF_8);

        assertTrue(exportedXml.indexOf("<BoQCtgy RNoPart=\"2\">")
                < exportedXml.indexOf("<BoQCtgy RNoPart=\"1\">"));
        assertTrue(exportedXml.contains("RNoPart=\"5\""));
        assertTrue(exportedXml.contains("<Qty>4</Qty>"));
        assertTrue(exportedXml.contains("<QU>Stk</QU>"));
        assertTrue(exportedXml.contains("<UP>12.5</UP>"));
        assertTrue(exportedXml.contains("<TP>50.0</TP>"));
        assertTrue(exportedXml.contains("Neuer Kurztext"));
        assertTrue(exportedXml.contains("Neuer Langtext"));
        assertTrue(exportedXml.contains("Neue Position"));
        assertTrue(exportedXml.contains("Neu erfasst"));
        assertTrue(exportedXml.contains("<BoQCtgy RNoPart=\"2\">"));
        assertTrue(!exportedXml.contains("<Item RNoPart=\"2\""));
        assertTrue(exportedXml.contains("Neuer Bereich"));
        assertTrue(exportedXml.contains("<ComplBody>Typ X</ComplBody>"));
        assertTrue(!exportedXml.contains("Zu löschen"));
        assertTrue(!exportedXml.contains("<Item RNoPart=\"2\""));

        byte[] converted = new GaebFormatConverter().convert(exported, GaebSchemaVersion.DA87);
        assertTrue(new String(converted, StandardCharsets.UTF_8)
                .contains("http://www.gaeb.de/GAEB_DA_XML/DA87/3.3"));
        var reparsed = new GaebXmlParser().parse(new ByteArrayInputStream(converted));
        assertTrue(reparsed.getBoqs().get(0).getPositions().stream()
                .anyMatch(position -> "1.5".equals(position.getNumber())
                        && "Neuer Kurztext".equals(position.getShortText())
                        && new BigDecimal("12.5").compareTo(position.getUnitPrice()) == 0));
        assertTrue(reparsed.getBoqs().get(0).getPositions().stream()
                .anyMatch(position -> "1.6".equals(position.getNumber())
                        && "Neue Position".equals(position.getShortText())));
        assertTrue(reparsed.getBoqs().get(0).getPositions().stream()
                .anyMatch(position -> "2.3".equals(position.getNumber())
                        && "Position in neuem Abschnitt".equals(position.getShortText())));
        assertTrue(reparsed.getBoqs().get(0).getPositions().stream()
                .anyMatch(position -> "2".equals(position.getNumber())
                        && position.isHierarchyStage()
                        && "Neuer Bereich".equals(position.getShortText())
                        && position.getLongText() == null
                        && position.getQuantity() == null
                        && position.getUnit() == null
                        && position.getUnitPrice() == null));
    }

    @Test
    void writesBidderTextComplementBodyBackToXml() {
        GaebExportService service = new GaebExportService(new GaebFormatConverter());

        GaebPosition position = new GaebPosition();
        position.setNumber("1");
        position.setQuantity(BigDecimal.ONE);
        position.setUnitPrice(new BigDecimal("12.50"));

        GaebTextComplement textComplement = new GaebTextComplement();
        textComplement.setMarkLabel("52");
        textComplement.setRequired(true);
        textComplement.setBody("Produkt B");
        position.setBidderTextComplements(List.of(textComplement));

        String xml = """
                <GAEB>
                  <Item RNoPart="1">
                    <Qty>1.000</Qty>
                    <UP>10.00</UP>
                    <TP>10.00</TP>
                    <Description>
                      <CompleteText>
                        <ComplTSB>Yes</ComplTSB>
                        <DetailTxt>
                          <TextComplement MarkLbl="52" Kind="Bidder">
                            <ComplBody>Alt</ComplBody>
                          </TextComplement>
                        </DetailTxt>
                      </CompleteText>
                    </Description>
                  </Item>
                </GAEB>
                """;

        byte[] exported = service.exportWithPrices(xml.getBytes(StandardCharsets.UTF_8), List.of(position));
        String exportedXml = new String(exported, StandardCharsets.UTF_8);

        assertTrue(exportedXml.contains("<ComplBody>Produkt B</ComplBody>"));
        assertTrue(exportedXml.contains("<UP>12.50</UP>"));
    }
}

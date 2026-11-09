package com.example.gaebviewer.application.gaeb;

import com.example.gaebviewer.domain.GaebPosition;
import com.example.gaebviewer.domain.GaebTextComplement;
import com.example.gaebviewer.infrastructure.gaeb.GaebXmlParser;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class GaebExportServiceTest {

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

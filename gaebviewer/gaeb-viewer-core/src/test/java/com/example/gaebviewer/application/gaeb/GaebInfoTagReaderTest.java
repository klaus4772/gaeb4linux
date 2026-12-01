package com.example.gaebviewer.application.gaeb;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GaebInfoTagReaderTest {

    @Test
    void readsAllProjectSettingsSectionsAndIgnoresInternalGaebInfo() {
        String xml = """
                <GAEB>
                  <GAEBInfo><Internal>ignored</Internal></GAEBInfo>
                  <PrjInfo><NamePrj>Projekt</NamePrj></PrjInfo>
                  <Award><AwardInfo><BidDate>2026-01-01</BidDate></AwardInfo></Award>
                  <Invoice><InvoiceInfo><InvoiceNo>R-1</InvoiceNo></InvoiceInfo></Invoice>
                  <Order><OrderInfo><OrderNo>B-1</OrderNo></OrderInfo></Order>
                  <AddText><Text>Zusatz</Text></AddText>
                </GAEB>
                """;

        Map<String, String> sections = GaebInfoTagReader.read(xml.getBytes(StandardCharsets.UTF_8)).stream()
                .collect(Collectors.toMap(
                        GaebInfoTagReader.InfoEntry::section,
                        GaebInfoTagReader.InfoEntry::value,
                        (first, ignored) -> first));

        assertEquals(Map.of(
                "Projektinformation", "Projekt",
                "Vergabe", "2026-01-01",
                "Rechnung", "R-1",
                "Bestellung", "B-1",
                "Zusätzliche Information", "Zusatz"), sections);
        assertFalse(sections.containsKey("GAEBInfo"));
    }

    @Test
    void updatesASelectedTagWithoutChangingOtherSections() {
        byte[] xml = """
                <GAEB>
                  <PrjInfo><NamePrj>Alt</NamePrj></PrjInfo>
                  <AddText><Text>Bleibt</Text></AddText>
                </GAEB>
                """.getBytes(StandardCharsets.UTF_8);
        GaebInfoTagReader.InfoEntry projectName = GaebInfoTagReader.read(xml).get(0);

        byte[] updated = GaebInfoTagReader.updateValues(xml, Map.of(projectName.path(), "Neu"));
        Map<String, String> values = GaebInfoTagReader.read(updated).stream()
                .collect(Collectors.toMap(
                        GaebInfoTagReader.InfoEntry::section,
                        GaebInfoTagReader.InfoEntry::value));

        assertEquals(Map.of("Projektinformation", "Neu", "Zusätzliche Information", "Bleibt"), values);
    }

    @Test
    void showsEverySchemaProjectFieldEvenWhenProjectInfoIsMissing() {
        var fields = GaebInfoTagReader.readProjectFields("<GAEB><Award/></GAEB>".getBytes(StandardCharsets.UTF_8));
        assertEquals(List.of("NamePrj", "PrjID", "LblPrj", "Descrip", "Cur", "CurLbl",
                "BidCommPerm", "AlterBidPerm", "AddText", "UPFracDig", "CtlgAssign"),
                fields.stream().map(GaebInfoTagReader.ProjectField::name).toList());
        assertTrue(fields.stream().allMatch(field -> field.value().isEmpty()));
        assertEquals(List.of("Yes", "No"), fields.get(6).options());
        assertEquals(List.of("Yes"), fields.get(7).options());
        assertEquals(List.of("2", "3"), fields.get(9).options());
    }

    @Test
    void createsAndRemovesProjectFieldsInNamespaceAndSchemaOrderWithoutDamagingStructuredContent() {
        byte[] xml = """
                <g:GAEB xmlns:g="http://www.gaeb.de/GAEB_DA_XML/DA81/3.3">
                  <g:PrjInfo><g:Descrip><g:p><g:span>formatierter Text</g:span></g:p></g:Descrip>
                    <g:AddText><g:DetailAddText>Erster</g:DetailAddText></g:AddText>
                    <g:AddText><g:DetailAddText>Zweiter</g:DetailAddText></g:AddText>
                  </g:PrjInfo><g:Award/>
                </g:GAEB>
                """.getBytes(StandardCharsets.UTF_8);
        var fields = GaebInfoTagReader.readProjectFields(xml);
        assertEquals("DetailAddText: Erster\nDetailAddText: Zweiter", fields.get(8).value());
        byte[] updated = GaebInfoTagReader.updateValues(xml, Map.of(
                fields.get(1).path(), "0123456789ABCDEF0123456789ABCDEF",
                fields.get(6).path(), "No", fields.get(9).path(), "3"));
        String text = new String(updated, StandardCharsets.UTF_8);
        assertTrue(text.indexOf("<g:PrjID>") < text.indexOf("<g:Descrip>"));
        assertTrue(text.indexOf("<g:BidCommPerm>") < text.indexOf("<g:AddText>"));
        assertTrue(text.indexOf("<g:AddText>") < text.indexOf("<g:UPFracDig>"));
        assertTrue(text.contains("<g:span>formatierter Text</g:span>"));
        assertTrue(text.contains("<g:DetailAddText>Erster</g:DetailAddText>"));
        assertTrue(text.contains("<g:DetailAddText>Zweiter</g:DetailAddText>"));
        assertEquals("0123456789ABCDEF0123456789ABCDEF",
                GaebInfoTagReader.readProjectFields(updated).get(1).value());
        updated = GaebInfoTagReader.updateValues(updated, Map.of(fields.get(6).path(), ""));
        assertFalse(new String(updated, StandardCharsets.UTF_8).contains("BidCommPerm"));
    }

    @Test
    void createsMissingProjectContainerOnlyForNonemptyValues() {
        byte[] xml = "<GAEB><Award/></GAEB>".getBytes(StandardCharsets.UTF_8);
        var fields = GaebInfoTagReader.readProjectFields(xml);
        byte[] unchanged = GaebInfoTagReader.updateValues(xml, Map.of(fields.get(1).path(), ""));
        assertFalse(new String(unchanged, StandardCharsets.UTF_8).contains("PrjInfo"));
        byte[] updated = GaebInfoTagReader.updateValues(xml, Map.of(fields.get(1).path(), "ABC"));
        String text = new String(updated, StandardCharsets.UTF_8);
        assertTrue(text.indexOf("<PrjInfo>") < text.indexOf("<Award"));
        assertEquals("ABC", GaebInfoTagReader.readProjectFields(updated).get(1).value());
    }

    @Test
    void createsReadsUpdatesAndDeletesSchemaOrderedMetadataRecords() {
        byte[] xml = """
                <GAEB>
                  <Award>
                    <AwardInfo><BidDate>2026-01-01</BidDate></AwardInfo>
                    <OWN><Address><Name1>Auftraggeber</Name1></Address></OWN>
                  </Award>
                </GAEB>
                """.getBytes(StandardCharsets.UTF_8);
        String awardInfoPath = GaebInfoTagReader.readContainerContexts(xml, "AwardInfo").get(0).path();
        String ownerAddressPath = GaebInfoTagReader.readContainerContexts(xml, "Address").get(0).path();

        byte[] updated = GaebInfoTagReader.createRecord(xml, awardInfoPath, "CashDiscount", Map.of(
                "CashDiscDays", "",
                "CashDiscDays@Days", "14",
                "CashDiscDays@TypeOfDays", "calendar days",
                "DiscountPcnt", "2.5"));
        GaebInfoTagReader.XmlRecord discount = GaebInfoTagReader.readRecords(updated, "CashDiscount").get(0);
        assertEquals("14", discount.values().get("CashDiscDays@Days"));
        assertEquals("calendar days", discount.values().get("CashDiscDays@TypeOfDays"));
        assertEquals("2.5", discount.values().get("DiscountPcnt"));

        updated = GaebInfoTagReader.createRecord(updated, awardInfoPath, "COInfo",
                Map.of("CONo", "1", "COStatus", "Filed"));
        String serialized = new String(updated, StandardCharsets.UTF_8);
        assertTrue(serialized.indexOf("<BidDate>") < serialized.indexOf("<COInfo>"));
        assertTrue(serialized.indexOf("<COInfo>") < serialized.indexOf("<CashDiscount>"));

        updated = GaebInfoTagReader.updateRecord(updated, discount.path(),
                Map.of("CashDiscDate", "2026-02-01", "DiscountPcnt", "3"));
        GaebInfoTagReader.XmlRecord updatedDiscount = GaebInfoTagReader.readRecords(updated, "CashDiscount").get(0);
        assertEquals("2026-02-01", updatedDiscount.values().get("CashDiscDate"));
        assertFalse(updatedDiscount.values().containsKey("CashDiscDays@Days"));

        updated = GaebInfoTagReader.createRecord(updated, ownerAddressPath, "Bank",
                Map.of("LblBank", "Hausbank", "IBAN", "DE001234"));
        assertEquals("DE001234", GaebInfoTagReader.readRecords(updated, "Bank").get(0).values().get("IBAN"));
        updated = GaebInfoTagReader.deleteRecord(updated, GaebInfoTagReader.readRecords(updated, "Bank").get(0).path());
        assertTrue(GaebInfoTagReader.readRecords(updated, "Bank").isEmpty());
    }
}

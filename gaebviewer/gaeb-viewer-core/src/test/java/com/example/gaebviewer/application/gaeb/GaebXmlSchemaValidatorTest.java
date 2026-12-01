package com.example.gaebviewer.application.gaeb;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GaebXmlSchemaValidatorTest {

    private final GaebXmlSchemaValidator validator = new GaebXmlSchemaValidator();

    @Test
    void validatesFullDocumentAgainstTheSelectedExchangeSchema() {
        assertDoesNotThrow(() -> validator.validate(minimalDocument(GaebSchemaVersion.DA81), GaebSchemaVersion.DA81));
    }

    @Test
    void rejectsInvalidContentAndUnexpectedExchangePhase() {
        byte[] invalidDocument = new String(minimalDocument(GaebSchemaVersion.DA81), StandardCharsets.UTF_8)
                .replace("<Version>3.3</Version>", "<Version>3.2</Version>")
                .getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(invalidDocument, GaebSchemaVersion.DA81));
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate(minimalDocument(GaebSchemaVersion.DA81), GaebSchemaVersion.DA87));
    }

    @Test
    void newProjectMetadataProducesSchemaCompliantDa81Xml() {
        byte[] initialized = GaebInfoTagReader.initializeNewProject(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8),
                Map.of("NamePrj", "Schema Test", "BidCommPerm", "Yes", "AlterBidPerm", "Yes"),
                Map.of("Cur", "EUR"));

        assertDoesNotThrow(() -> validator.validate(initialized, GaebSchemaVersion.DA81));
        var fields = GaebInfoTagReader.readProjectFields(initialized);
        byte[] updated = GaebInfoTagReader.updateValues(initialized, Map.of(
                fields.get(1).path(), "0123456789ABCDEF0123456789ABCDEF",
                fields.get(4).path(), "EUR",
                fields.get(5).path(), "Euro",
                fields.get(6).path(), "No",
                fields.get(7).path(), "",
                fields.get(9).path(), "3"));
        assertDoesNotThrow(() -> validator.validate(updated, GaebSchemaVersion.DA81));
    }

    private byte[] minimalDocument(GaebSchemaVersion version) {
        return ("""
                <GAEB xmlns="http://www.gaeb.de/GAEB_DA_XML/DA%s/3.3">
                  <GAEBInfo>
                    <Version>3.3</Version>
                    <VersDate>2021-05</VersDate>
                    <Date>2026-01-01</Date>
                  </GAEBInfo>
                  <PrjInfo><NamePrj>Test</NamePrj></PrjInfo>
                  <Award><DP>%s</DP><AwardInfo/><CTR/></Award>
                </GAEB>
                """.formatted(version.getDaNumber(), version.getDaNumber()))
                .getBytes(StandardCharsets.UTF_8);
    }
}

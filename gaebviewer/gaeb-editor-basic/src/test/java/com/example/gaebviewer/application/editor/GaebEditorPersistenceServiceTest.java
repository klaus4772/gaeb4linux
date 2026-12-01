package com.example.gaebviewer.application.editor;

import com.example.gaebviewer.EditorTestApplication;
import com.example.gaebviewer.domain.GaebBoQ;
import com.example.gaebviewer.domain.GaebAreaData;
import com.example.gaebviewer.domain.GaebPosition;
import com.example.gaebviewer.domain.GaebProject;
import com.example.gaebviewer.domain.GaebTextComplement;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentOzLevelEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionExtraEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebAllowedUnitEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(classes = EditorTestApplication.class)
@Transactional
class GaebEditorPersistenceServiceTest {

    @Autowired
    private GaebEditorPersistenceService service;

    @Autowired
    private GaebEditorSettingsService settingsService;

    @Autowired
    private EditorApplicationService editorApplicationService;

    @Autowired
    private EntityManager entityManager;

    @Test
    void createsAreasOnlyInConfiguredLevelsAndEnforcesNumbersAndAlternatives() {
        UUID id = service.createNewEmptyDocument("LV").getId();
        GaebAreaData alternative = new GaebAreaData(1, "Filed", 10, 0, true, null);
        assertThatThrownBy(() -> service.createArea(id, null, new AreaCreateCommand("1", "Ohne Stufe", alternative)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.addOzLevel(id, "\u0001Titel", 2, 1, "0", true))
                .hasMessageContaining("XML-Zeichen");
        service.addOzLevel(id, "Oberstufe", 2, 1, "0", true);
        assertThatThrownBy(() -> service.createArea(id, null, new AreaCreateCommand("01", "Text\u0001", alternative)))
                .hasMessageContaining("XML-Zeichen");
        service.addOzLevel(id, "Unterstufe", 3, 1, "0", false);
        GaebEditorPositionEntity first = service.createArea(id, null,
                new AreaCreateCommand("01", "Zeile 1\nZeile 2\n\nAbsatz", alternative));
        assertThatThrownBy(() -> service.updateHierarchyStageText(first.getId(), "Text\tTab"))
                .hasMessageContaining("Tabulatoren");
        assertThatThrownBy(() -> service.createArea(id, null, new AreaCreateCommand("1", "Doppelt", alternative)))
                .hasMessageContaining("bereits vergeben");
        assertThatThrownBy(() -> service.createArea(id, null, new AreaCreateCommand("AB", "Falsch", alternative)))
                .hasMessageContaining("OZ");
        assertThatThrownBy(() -> service.createArea(id, null, new AreaCreateCommand("02", "Alternative", alternative)))
                .hasMessageContaining("Kombination");
        GaebAreaData other = new GaebAreaData(0, null, 10, 1, false, new BigDecimal("5.5"));
        GaebEditorPositionEntity child = service.createArea(id, first.getId(),
                new AreaCreateCommand("A1", "Unterbereich", other));
        assertThat(child.getPositionNumber()).isEqualTo("01.A1");
        entityManager.flush();
        entityManager.clear();
        assertThat(service.areaData(service.loadPosition(child.getId()).orElseThrow())).isEqualTo(other);
        assertThat(service.usedAlternativeNumbers(id).get(10)).containsExactlyInAnyOrder(0, 1);
        service.removeAreaDiscount(id, child.getId());
        assertThat(service.areaData(service.loadPosition(child.getId()).orElseThrow()).discountPercent()).isNull();
        assertThat(service.areaData(service.loadPosition(child.getId()).orElseThrow()).alternativeSerial()).isEqualTo(1);
        service.deletePosition(child.getId());
        assertThat(service.usedAlternativeNumbers(id).get(10)).containsExactly(0);
    }

    @Test
    void cannotCreateAreaAfterDeletingLastLevel() {
        UUID id = service.createNewEmptyDocument("LV").getId();
        service.addOzLevel(id, "Stufe", 2, 1, "0", true);
        service.deleteHierarchyLevel(id, 1);
        assertThat(service.loadHierarchyLevels(id)).isEmpty();
        assertThatThrownBy(() -> service.createArea(id, null,
                new AreaCreateCommand("1", "Bereich", new GaebAreaData(0, null, null, null, null, null))))
                .hasMessageContaining("keine Stufe");
    }

    @Test
    void importPersistsOriginalBytesUntouchedAndAStructuredPositionMirror() {
        byte[] original = "<GAEB>dummy original content</GAEB>".getBytes(StandardCharsets.UTF_8);
        GaebProject project = sampleProject();

        GaebDocumentEntity document = service.importDocument(original, "test.d81", project);

        assertThat(document.getId()).isNotNull();
        assertThat(document.getProjectNumber()).isEqualTo("P00001");
        assertThat(document.getOriginalContent()).isEqualTo(original);
        assertThat(service.exportOriginalBytes(document.getId())).isEqualTo(original);

        List<GaebEditorPositionEntity> positions = service.loadPositions(document.getId());
        assertThat(positions).hasSize(2);
        assertThat(positions.get(0).getPositionNumber()).isEqualTo("1.1");
        assertThat(positions.get(0).getOriginalPositionNumber()).isEqualTo("1.1");
        assertThat(positions.get(1).getPositionNumber()).isEqualTo("1.2");
        assertThat(service.loadOzLevels(document.getId())).hasSize(2)
                .extracting(GaebDocumentOzLevelEntity::getLevelLabel)
                .containsExactly("Los", "Hauptabschnitt");
    }

    @Test
    void importAndMetadataUpdatesKeepGaebPrjIdSeparateFromProjectNumber() {
        byte[] original = """
                <GAEB><PrjInfo><PrjID>0123456789ABCDEF0123456789ABCDEF</PrjID></PrjInfo></GAEB>
                """.getBytes(StandardCharsets.UTF_8);
        GaebDocumentEntity document = service.importDocument(original, "test.x81", sampleProject());
        assertThat(document.getPrjId()).isEqualTo("0123456789ABCDEF0123456789ABCDEF");
        assertThat(document.getProjectNumber()).isEqualTo("P00001");
        GaebDocumentEntity updated = service.updateMetadataTags(document.getId(), java.util.Map.of(
                "/GAEB[1]/PrjInfo[1]/PrjID[1]", "FEDCBA9876543210FEDCBA9876543210"));
        assertThat(updated.getPrjId()).isEqualTo("FEDCBA9876543210FEDCBA9876543210");
        assertThat(service.exportOriginalBytes(document.getId())).isEqualTo(original);
    }

    @Test
    void newHierarchyLevelCanBeAddedAndUsedForStages() {
        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject(), true);
        UUID documentId = document.getId();

        assertThrows(IllegalArgumentException.class, () -> service.createHierarchyStages(
                documentId, null, List.of(new HierarchyStageCreateCommand("9.1.1", "Zu tief"))));

        service.addOzLevel(documentId, null, 2, 1, "0", false);

        assertThat(service.loadOzLevels(documentId)).extracting(GaebDocumentOzLevelEntity::getLevelLabel)
                .containsExactly("Abschnitt", "Los", "Hauptabschnitt");
        assertThat(service.loadDocument(documentId).orElseThrow().getHierarchyLevelCount()).isEqualTo(3);
        service.createHierarchyStages(documentId, null, List.of(
                new HierarchyStageCreateCommand("9", "Los"),
                new HierarchyStageCreateCommand("9.1", "Haupt"),
                new HierarchyStageCreateCommand("9.1.1", "Abschnitt")));
    }

    @Test
    void managesActualHierarchyDefinitionsAndProtectsUsedStages() {
        String xml = """
                <GAEB xmlns="http://www.gaeb.de/GAEB_DA_XML/DA83/3.3"><BoQ><BoQInfo>
                <BoQBkdn><Type>BoQLevel</Type><LblBoQBkdn>Erste</LblBoQBkdn><Length>2</Length><Num>No</Num></BoQBkdn>
                <BoQBkdn><Type>BoQLevel</Type><LblBoQBkdn>Zweite</LblBoQBkdn><Length>2</Length><Num>No</Num></BoQBkdn>
                <BoQBkdn><Type>BoQLevel</Type><LblBoQBkdn>Dritte</LblBoQBkdn><Length>2</Length><Num>No</Num></BoQBkdn>
                <BoQBkdn><Type>Item</Type><Length>4</Length><Num>Yes</Num></BoQBkdn>
                </BoQInfo><BoQBody/></BoQ></GAEB>
                """;
        byte[] original = xml.getBytes(StandardCharsets.UTF_8);
        UUID id = service.importDocument(original, "test.d83", sampleProject()).getId();
        assertThat(service.loadHierarchyLevels(id))
                .extracting(level -> level.label()).containsExactly("Erste", "Zweite", "Dritte");
        assertThatThrownBy(() -> service.deleteHierarchyLevel(id, 1))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Positionen oder Gruppen");
        assertThatThrownBy(() -> service.deleteHierarchyLevel(id, 2))
                .isInstanceOf(IllegalStateException.class);
        service.updateHierarchyLevel(id, 1, "Geändert", 3, true);
        service.deleteHierarchyLevel(id, 3);
        entityManager.flush();
        entityManager.clear();

        assertThat(service.loadHierarchyLevels(id)).hasSize(2)
                .first().satisfies(level -> {
                    assertThat(level.label()).isEqualTo("Geändert");
                    assertThat(level.length()).isEqualTo(3);
                    assertThat(level.numeric()).isTrue();
                });
        assertThat(service.loadOzLevels(id).get(0).getDigits()).isEqualTo(3);
        assertThat(service.loadPositions(id)).hasSize(2);
        assertThat(service.exportOriginalBytes(id)).isEqualTo(original);
        assertThat(new String(service.loadDocument(id).orElseThrow().getHierarchyContent(), StandardCharsets.UTF_8))
                .contains("<Type>Item</Type>").doesNotContain("Dritte");
    }

    @Test
    void rejectsChangingStageWhenExistingNumbersWouldBeInvalid() {
        String xml = """
                <GAEB><BoQ><BoQInfo><BoQBkdn><Type>BoQLevel</Type><LblBoQBkdn>A</LblBoQBkdn>
                <Length>2</Length><Num>No</Num></BoQBkdn></BoQInfo><BoQBody/></BoQ></GAEB>
                """;
        GaebProject project = sampleProject();
        project.getBoqs().get(0).getPositions().get(0).setNumber("1A.1");
        UUID id = service.importDocument(xml.getBytes(StandardCharsets.UTF_8), "test.d83", project).getId();
        assertThatThrownBy(() -> service.updateHierarchyLevel(id, 1, "A", 2, true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("1A.1");
        assertThatThrownBy(() -> service.updateHierarchyLevel(id, 1, "A", 1, false))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("1A.1");
        assertThat(service.loadHierarchyLevels(id).get(0).numeric()).isFalse();
    }

    @Test
    void deletingUnusedMiddleStageKeepsRemainingDefinitionsAndOzsAligned() {
        UUID id = service.createNewEmptyDocument("Leeres LV").getId();
        service.addOzLevel(id, "Erste", 2, 1, "0", true);
        service.addOzLevel(id, "Zweite", 3, 1, "0", false);
        service.addOzLevel(id, "Dritte", 4, 1, "0", true);

        service.deleteHierarchyLevel(id, 2);
        entityManager.flush();
        entityManager.clear();

        assertThat(service.loadHierarchyLevels(id))
                .extracting(level -> level.levelNo() + ":" + level.label())
                .containsExactly("1:Erste", "2:Dritte");
        assertThat(service.loadOzLevels(id))
                .extracting(level -> level.getLevelNo() + ":" + level.getLevelLabel())
                .containsExactly("1:Erste", "2:Dritte", "3:Ebene 1");
        service.updateHierarchyLevel(id, 2, "Neu", 5, false);
        assertThat(service.loadOzLevels(id).get(1).getDigits()).isEqualTo(5);
        assertThat(service.loadPositions(id)).isEmpty();
    }

    @Test
    void deletingAStageWithAGroupIsRejected() {
        UUID id = service.createNewEmptyDocument("Leeres LV").getId();
        service.addOzLevel(id, "Titel", 2, 1, "0", false);
        service.createHierarchyStages(id, null, List.of(new HierarchyStageCreateCommand("01", "Gruppe")));

        assertThatThrownBy(() -> service.deleteHierarchyLevel(id, 1))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Positionen oder Gruppen");
        assertThat(service.loadHierarchyLevels(id)).hasSize(1);
    }

    @Test
    void addingHierarchyLevelPersistsOnlyTheDefinitionAndEnforcesGaebLimit() {
        String xml = """
                <GAEB xmlns="http://www.gaeb.de/GAEB_DA_XML/DA83/3.3">
                  <BoQ><BoQInfo>
                    <BoQBkdn><Type>BoQLevel</Type><LblBoQBkdn>Vorhanden</LblBoQBkdn><Length>2</Length><Num>No</Num></BoQBkdn>
                    <BoQBkdn><Type>Item</Type><Length>4</Length><Num>Yes</Num></BoQBkdn>
                    <Totals/>
                  </BoQInfo><BoQBody/></BoQ>
                </GAEB>
                """;
        byte[] original = xml.getBytes(StandardCharsets.UTF_8);
        GaebDocumentEntity document = service.importDocument(original, "test.d83", sampleProject());
        UUID id = document.getId();
        List<UUID> positionIds = service.loadPositions(id).stream().map(GaebEditorPositionEntity::getId).toList();
        String label = "A".repeat(40);

        service.addOzLevel(id, label, 14, 1, "0", true);

        entityManager.flush();
        entityManager.clear();
        assertThat(service.loadPositions(id)).extracting(GaebEditorPositionEntity::getId).containsExactlyElementsOf(positionIds);
        assertThat(service.exportOriginalBytes(id)).isEqualTo(original);
        String working = new String(service.loadDocument(id).orElseThrow().getHierarchyContent(), StandardCharsets.UTF_8);
        assertThat(working).containsPattern("<LblBoQBkdn>" + label
                + "</LblBoQBkdn>\\s*<Length>14</Length>\\s*<Num>Yes</Num>");
        assertThat(working.indexOf(label)).isLessThan(working.indexOf("<Type>Item</Type>"));

        assertThatThrownBy(() -> service.addOzLevel(id, "X".repeat(41), 2, 1, "0", false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.addOzLevel(id, "Zu lang", 15, 1, "0", false))
                .isInstanceOf(IllegalArgumentException.class);
        for (int i = 0; i < 4; i++) {
            service.addOzLevel(id, "Weitere " + i, 2, 1, "0", false);
        }
        entityManager.flush();
        entityManager.clear();
        working = new String(service.loadDocument(id).orElseThrow().getHierarchyContent(), StandardCharsets.UTF_8);
        assertThat(working).containsPattern("<LblBoQBkdn>Weitere 0</LblBoQBkdn>"
                + "\\s*<Length>2</Length>\\s*<Num>No</Num>");
        assertThatThrownBy(() -> service.addOzLevel(id, "Achte", 2, 1, "0", false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("7");
        assertThat(service.loadPositions(id)).extracting(GaebEditorPositionEntity::getId).containsExactlyElementsOf(positionIds);
    }

    @Test
    void importPersistsGaebVersionLabelsLongerThanTwentyCharacters() {
        GaebProject project = sampleProject();
        String version = "GAEB XML exchange format version 3.3";
        project.setGaebVersion(version);

        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", project);

        assertThat(service.loadDocument(document.getId()).orElseThrow().getGaebVersion())
                .isEqualTo(version);
    }

    @Test
    void updateMetadataPersistsAllFieldsAndReplacesOzStructure() {
        GaebDocumentEntity original = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject());
        String projectNumber = original.getProjectNumber();

        NewLvCreationCommand command = new NewLvCreationCommand(
                "Neuer Projektname", "Projektbeschreibung", "2", "Leistungsbeschreibung", "BoQ-Label",
                null, null, "EUR", "Euro", "12345678", null, null, null,
                null, null, null, "Abgabeort", "5", "Jahre", "Vertragsnummer", null,
                null, "Kategorie",
                List.of(new NewLvOzLevelCommand(1, "Titel", 3, 2, "0"),
                        new NewLvOzLevelCommand(2, "Position", 4, 1, "0")));

        service.updateMetadata(original.getId(), command);

        GaebDocumentEntity updated = service.loadDocument(original.getId()).orElseThrow();
        assertThat(updated.getProjectNumber()).isEqualTo(projectNumber);
        assertThat(updated.getProjectName()).isEqualTo("Neuer Projektname");
        assertThat(updated.getLblPrj()).isEqualTo("Projektbeschreibung");
        assertThat(updated.getBoqId()).isEqualTo("2");
        assertThat(updated.getNameValue()).isEqualTo("Leistungsbeschreibung");
        assertThat(updated.getCur()).isEqualTo("EUR");
        assertThat(updated.getCurrencyCode()).isEqualTo("EUR");
        assertThat(updated.getSubmLoc()).isEqualTo("Abgabeort");
        assertThat(updated.getHierarchyLevelCount()).isEqualTo(2);
        assertThat(service.loadOzLevels(original.getId()))
                .extracting(GaebDocumentOzLevelEntity::getLevelLabel)
                .containsExactly("Titel", "Position");
    }

    @Test
    void editingTextQuantityUnitAndPriceUpdatesOnlyTheStructuredCopy() {
        byte[] original = "<GAEB/>".getBytes(StandardCharsets.UTF_8);
        GaebDocumentEntity document = service.importDocument(original, "test.d81", sampleProject());
        UUID positionId = service.loadPositions(document.getId()).get(0).getId();

        service.updateText(positionId, "Neuer Kurztext", "Neuer Langtext");
        service.updateQuantityAndUnit(positionId, new BigDecimal("12.500"), "m2");
        service.updateUnitPrice(positionId, new BigDecimal("9.99"));

        GaebEditorPositionEntity updated = service.loadPositions(document.getId()).get(0);
        assertThat(updated.getShortText()).isEqualTo("Neuer Kurztext");
        assertThat(updated.getLongText()).isEqualTo("Neuer Langtext");
        assertThat(updated.getQuantity()).isEqualByComparingTo("12.500");
        assertThat(updated.getUnit()).isEqualTo("m2");
        assertThat(updated.getUnitPrice()).isEqualByComparingTo("9.99");

        // The original file must remain byte-for-byte unchanged by structural edits.
        assertThat(service.exportOriginalBytes(document.getId())).isEqualTo(original);
    }

    @Test
    void updatePositionCommitsAllEditableFieldsAtOnce() {
        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject());
        UUID positionId = service.loadPositions(document.getId()).get(0).getId();

        service.updatePosition(positionId, "1.1a", "Kurz", "Lang",
                new BigDecimal("3.000"), "St", new BigDecimal("42.00"));

        GaebEditorPositionEntity updated = service.loadPositions(document.getId()).get(0);
        assertThat(updated.getPositionNumber()).isEqualTo("1.1a");
        assertThat(updated.getShortText()).isEqualTo("Kurz");
        assertThat(updated.getLongText()).isEqualTo("Lang");
        assertThat(updated.getQuantity()).isEqualByComparingTo("3.000");
        assertThat(updated.getUnit()).isEqualTo("St");
        assertThat(updated.getUnitPrice()).isEqualByComparingTo("42.00");
        editorApplicationService.updatePosition(document.getId(), positionId,
                new PositionUpdateCommand(null, null, null, null, null, null, null, "m²", true,
                        "INT-01", true));
        assertThat(service.loadPositions(document.getId()).get(0).getInternalUnit()).isEqualTo("m²");
        assertThat(service.loadPositions(document.getId()).get(0).getInternalServiceNumber()).isEqualTo("INT-01");
    }

    @Test
    void allowedUnitsSupportDimensionsAndRejectEquivalentAliases() {
        GaebAllowedUnitEntity unit = settingsService.addAllowedUnit("M²", 2);

        GaebAllowedUnitEntity persisted = settingsService.loadAllowedUnits().get(0);
        assertThat(persisted.getUnit()).isEqualTo("M²");
        assertThat(persisted.getDimension()).isEqualTo(2);
        assertThat(GaebEditorSettingsService.normalizeUnitForComparison("m2"))
                .isEqualTo(GaebEditorSettingsService.normalizeUnitForComparison("M²"));
        assertThat(GaebEditorSettingsService.normalizeUnitForComparison("Stck"))
                .isEqualTo(GaebEditorSettingsService.normalizeUnitForComparison("ST"));
        assertThatThrownBy(() -> settingsService.addAllowedUnit("m2", 2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> settingsService.addAllowedUnit("cm", 4))
                .isInstanceOf(IllegalArgumentException.class);

        settingsService.deleteAllowedUnit(unit.getId());
        assertThat(settingsService.loadAllowedUnits()).isEmpty();
    }

    @Test
    void internalServicesCanBeManagedAndRejectDuplicateNumbers() {
        var internalService = settingsService.addInternalService("L-001", "Erdarbeiten", "Aushub und Abtransport");
        assertThat(settingsService.loadInternalServices())
                .extracting("serviceNumber")
                .containsExactly("L-001");

        settingsService.updateInternalService(
                internalService.getId(), "L-002", "Bodenarbeiten", "Bearbeitung des Bodens");
        assertThat(settingsService.loadInternalServices().get(0).getShortText()).isEqualTo("Bodenarbeiten");
        assertThatThrownBy(() -> settingsService.addInternalService("L-002", "Andere Leistung", "Langtext"))
                .isInstanceOf(IllegalArgumentException.class);

        settingsService.deleteInternalService(internalService.getId());
        assertThat(settingsService.loadInternalServices()).isEmpty();
    }

    @Test
    void createsPositionAfterLastPositionInSelectedHierarchy() {
        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject());
        List<GaebEditorPositionEntity> existing = service.loadPositions(document.getId());

        GaebEditorPositionEntity created = editorApplicationService.createPosition(
                document.getId(),
                existing.get(0).getId(),
                new PositionCreateCommand("1.3", null, null, null, null, null, null));

        assertThat(service.loadPositions(document.getId()))
                .extracting(GaebEditorPositionEntity::getPositionNumber)
                .containsExactly("1.1", "1.2", "1.3");
        assertThat(created.getSortOrder()).isGreaterThan(existing.get(1).getSortOrder());
    }

    @Test
    void deletePositionIsASoftDeleteExcludedFromActivePositions() {
        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject());
        UUID positionId = service.loadPositions(document.getId()).get(0).getId();

        service.deletePosition(positionId);

        assertThat(service.loadPositions(document.getId())).hasSize(1);
    }

    @Test
    void deletingATitleAlsoSoftDeletesAllPositionsInItsHierarchy() {
        GaebProject project = new GaebProject();
        project.setGaebVersion("DA81");
        GaebBoQ boq = new GaebBoQ();
        boq.setTitle("Leistungsverzeichnis");

        GaebPosition title = new GaebPosition();
        title.setNumber("1");
        GaebPosition child = new GaebPosition();
        child.setNumber("1.1");
        GaebPosition grandchild = new GaebPosition();
        grandchild.setNumber("1.1.1");
        GaebPosition sibling = new GaebPosition();
        sibling.setNumber("1.2");
        GaebPosition outside = new GaebPosition();
        outside.setNumber("2.1");
        boq.addPosition(title);
        boq.addPosition(child);
        boq.addPosition(grandchild);
        boq.addPosition(sibling);
        boq.addPosition(outside);
        project.addBoQ(boq);

        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", project);
        GaebEditorPositionEntity storedTitle = service.loadPositions(document.getId()).get(0);

        assertThat(service.countPositionDescendants(storedTitle.getId())).isEqualTo(3);
        service.deletePosition(storedTitle.getId());

        assertThat(service.loadPositions(document.getId()))
                .extracting(GaebEditorPositionEntity::getPositionNumber)
                .containsExactly("2.1");
    }

    @Test
    void renumberPositionChangesNumberButKeepsOriginalPositionNumber() {
        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject());
        UUID positionId = service.loadPositions(document.getId()).get(0).getId();

        service.renumberPosition(positionId, "2.1");

        GaebEditorPositionEntity renumbered = service.loadPositions(document.getId()).get(0);
        assertThat(renumbered.getPositionNumber()).isEqualTo("2.1");
        assertThat(renumbered.getOriginalPositionNumber()).isEqualTo("1.1");
    }

    @Test
    void positionsCanMoveWithinTheirSiblingOrderWithoutChangingTheirNumbers() {
        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject());
        List<GaebEditorPositionEntity> originalOrder = service.loadPositions(document.getId());
        UUID firstId = originalOrder.get(0).getId();
        UUID secondId = originalOrder.get(1).getId();

        assertThat(service.movePositionDown(firstId)).isTrue();
        assertThat(service.loadPositions(document.getId()))
                .extracting(GaebEditorPositionEntity::getId)
                .containsExactly(secondId, firstId);
        assertThat(service.loadPositions(document.getId()))
                .extracting(GaebEditorPositionEntity::getPositionNumber)
                .containsExactly("1.2", "1.1");

        assertThat(service.movePositionUp(firstId)).isTrue();
        assertThat(service.loadPositions(document.getId()))
                .extracting(GaebEditorPositionEntity::getId)
                .containsExactly(firstId, secondId);
        assertThat(service.movePositionUp(firstId)).isFalse();
    }

    @Test
    void copyPositionClonesFieldsAndTextComplementsAsANewPosition() {
        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject());
        UUID sourceId = service.loadPositions(document.getId()).get(0).getId();
        UUID followingPositionId = service.loadPositions(document.getId()).get(1).getId();

        GaebEditorPositionEntity copy = service.copyPosition(sourceId, "1.1a");

        assertThat(copy.getId()).isNotEqualTo(sourceId);
        assertThat(copy.getCopiedFromPositionId()).isEqualTo(sourceId);
        assertThat(copy.getPositionNumber()).isEqualTo("1.1a");
        assertThat(copy.getOriginalPositionNumber()).isNull();
        assertThat(copy.getShortText()).isEqualTo("Kurztext 1");
        assertThat(service.loadPositions(document.getId())).hasSize(3);
        assertThat(service.loadPositions(document.getId()))
                .extracting(GaebEditorPositionEntity::getId)
                .containsExactly(sourceId, copy.getId(), followingPositionId);
    }

    @Test
    void hierarchyStagesRemainDistinctWhenCopiedAndDeleteTheirDescendants() {
        GaebProject project = new GaebProject();
        project.setGaebVersion("DA81");
        GaebBoQ boq = new GaebBoQ();
        boq.setTitle("Leistungsverzeichnis");

        GaebPosition stage = new GaebPosition();
        stage.setNumber("1");
        stage.setShortText("Kapitel");
        stage.setHierarchyStage(true);
        GaebPosition child = new GaebPosition();
        child.setNumber("1.1");
        child.setShortText("Position");
        child.setQuantity(BigDecimal.ONE);
        child.setUnitPrice(new BigDecimal("2"));
        boq.addPosition(stage);
        boq.addPosition(child);
        project.addBoQ(boq);

        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", project);
        GaebEditorPositionEntity storedStage = service.loadPositions(document.getId()).get(0);
        GaebEditorPositionEntity storedChild = service.loadPositions(document.getId()).get(1);

        GaebEditorPositionEntity copy = service.copyPosition(storedStage.getId(), "2");
        assertThat(copy.isHierarchyStage()).isTrue();
        assertThat(copy.getShortText()).isEqualTo("Kapitel");
        assertThat(copy.getLongText()).isNull();
        assertThat(copy.getQuantity()).isNull();
        assertThat(copy.getUnit()).isNull();
        assertThat(copy.getUnitPrice()).isNull();
        assertThat(service.countPositionDescendants(storedStage.getId())).isEqualTo(1);

        assertThat(service.movePositionUp(copy.getId())).isTrue();
        assertThat(service.loadPositions(document.getId()))
                .extracting(GaebEditorPositionEntity::getId)
                .containsExactly(copy.getId(), storedStage.getId(), storedChild.getId());

        service.deletePosition(storedStage.getId());

        assertThat(service.loadPositions(document.getId()))
                .extracting(GaebEditorPositionEntity::getPositionNumber)
                .containsExactly("2");
        assertThat(service.loadPositions(document.getId()).get(0).isHierarchyStage()).isTrue();
    }

    @Test
    void insertsEmptyPositionWithRequestedNumberImmediatelyAfterSelectedPosition() {
        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject());
        List<GaebEditorPositionEntity> originalOrder = service.loadPositions(document.getId());
        GaebEditorPositionEntity selected = originalOrder.get(0);
        UUID followingPositionId = originalOrder.get(1).getId();

        GaebEditorPositionEntity inserted = service.insertEmptyPositionAfter(selected.getId(), "1.1a");

        assertThat(inserted.getPositionNumber()).isEqualTo("1.1a");
        assertThat(inserted.getOriginalPositionNumber()).isNull();
        assertThat(inserted.getShortText()).isNull();
        assertThat(inserted.getLongText()).isNull();
        assertThat(inserted.getQuantity()).isNull();
        assertThat(inserted.getUnit()).isNull();
        assertThat(inserted.getUnitPrice()).isNull();
        assertThat(inserted.getBoqIndex()).isEqualTo(selected.getBoqIndex());
        assertThat(service.loadPositions(document.getId()))
                .extracting(GaebEditorPositionEntity::getId)
                .containsExactly(selected.getId(), inserted.getId(), followingPositionId);
    }

    @Test
    void extraInfoIsStoredSeparatelyFromTheOriginalPositionData() {
        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject());
        UUID positionId = service.loadPositions(document.getId()).get(0).getId();

        GaebEditorPositionExtraEntity extra = service.saveExtraInfo(positionId, "Bitte pruefen", "OPEN", "klaus");

        assertThat(extra.getNote()).isEqualTo("Bitte pruefen");
        assertThat(extra.getReviewStatus()).isEqualTo("OPEN");
        assertThat(extra.getLastModifiedBy()).isEqualTo("klaus");
        // Saving extra info must not have touched the structured position mirror.
        assertThat(service.loadPositions(document.getId()).get(0).getShortText()).isEqualTo("Kurztext 1");
    }

    @Test
    void operatingOnAnUnknownPositionFails() {
        assertThrows(jakarta.persistence.EntityNotFoundException.class,
                () -> service.deletePosition(UUID.randomUUID()));
    }

    @Test
    void nonEditableLvAllowsOnlyUnitPriceAndTextComplements() {
        byte[] original = "<GAEB/>".getBytes(StandardCharsets.UTF_8);
        GaebDocumentEntity document = service.importDocument(original, "test.d81", sampleProject(), false);
        UUID positionId = service.loadPositions(document.getId()).get(0).getId();

        service.updateUnitPrice(positionId, new BigDecimal("7.50"));
        service.upsertTextComplement(positionId, "Neue Ergänzung");

        assertThatThrownBy(() -> service.updatePosition(positionId, "2.0", "x", "y",
                new BigDecimal("1"), "m", new BigDecimal("2")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.deletePosition(positionId))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.createPosition(document.getId(), "9.9",
                BigDecimal.ONE, "St", "neu", "neu", BigDecimal.TEN))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void creatingNewLvCreatesEditableProjectWithoutPositions() {
        GaebDocumentEntity document = service.createNewEmptyDocument("Neu");
        assertThat(document.getProjectNumber()).isEqualTo("P00001");
        assertThat(document.isEditable()).isTrue();
        assertThat(service.loadPositions(document.getId())).isEmpty();
    }

    @Test
    void creatingOrUpdatingPositionWithEmptyOzIsRejected() {
        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject(), true);
        UUID positionId = service.loadPositions(document.getId()).get(0).getId();

        assertThatThrownBy(() -> service.createPosition(document.getId(), "   ",
                BigDecimal.ONE, "St", "neu", "neu", BigDecimal.TEN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.updatePosition(positionId, "",
                "Kurz", "Lang", BigDecimal.ONE, "St", BigDecimal.TEN))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void editableModeCanBeSwitchedAfterImport() {
        GaebDocumentEntity document = service.importDocument(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), "test.d81", sampleProject(), false);
        UUID positionId = service.loadPositions(document.getId()).get(0).getId();

        assertThatThrownBy(() -> service.updatePosition(positionId, "2.0", "x", "y",
                new BigDecimal("1"), "m", new BigDecimal("2")))
                .isInstanceOf(IllegalStateException.class);

        service.updateEditableMode(document.getId(), true);
        service.updatePosition(positionId, "2.0", "x", "y",
                new BigDecimal("1"), "m", new BigDecimal("2"));

        GaebDocumentEntity reloaded = service.loadDocument(document.getId()).orElseThrow();
        assertThat(reloaded.isEditable()).isTrue();
    }

    @Test
    void originalDocumentRemainsUnchangedAfterEdits() {
        byte[] original = "<GAEB>ORIGINAL</GAEB>".getBytes(StandardCharsets.UTF_8);
        GaebDocumentEntity document = service.importDocument(original, "test.d81", sampleProject(), true);
        UUID positionId = service.loadPositions(document.getId()).get(0).getId();

        service.updateUnitPrice(positionId, new BigDecimal("99.99"));

        byte[] originalAfter = service.exportOriginalBytes(document.getId());
        assertThat(originalAfter).isEqualTo(original);
    }

    private GaebProject sampleProject() {
        GaebProject project = new GaebProject();
        project.setGaebVersion("DA81");
        project.setName("Testprojekt");

        GaebBoQ boq = new GaebBoQ();
        boq.setTitle("Leistungsverzeichnis");

        GaebPosition first = new GaebPosition();
        first.setNumber("1.1");
        first.setShortText("Kurztext 1");
        first.setLongText("Langtext 1");
        first.setQuantity(new BigDecimal("10"));
        first.setUnit("m");
        first.setUnitPrice(new BigDecimal("5.00"));

        GaebTextComplement complement = new GaebTextComplement();
        complement.setMarkLabel("A");
        complement.setCaption("Hersteller");
        complement.setBody("Acme");
        complement.setRequired(true);
        first.setBidderTextComplements(List.of(complement));

        GaebPosition second = new GaebPosition();
        second.setNumber("1.2");
        second.setShortText("Kurztext 2");
        second.setQuantity(new BigDecimal("2"));
        second.setUnit("St");
        second.setUnitPrice(new BigDecimal("100.00"));

        boq.addPosition(first);
        boq.addPosition(second);
        project.addBoQ(boq);
        return project;
    }
}

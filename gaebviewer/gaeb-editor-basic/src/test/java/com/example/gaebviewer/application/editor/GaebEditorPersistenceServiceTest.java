package com.example.gaebviewer.application.editor;

import com.example.gaebviewer.EditorTestApplication;
import com.example.gaebviewer.domain.GaebBoQ;
import com.example.gaebviewer.domain.GaebPosition;
import com.example.gaebviewer.domain.GaebProject;
import com.example.gaebviewer.domain.GaebTextComplement;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentOzLevelEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionExtraEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebAllowedUnitEntity;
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
                .containsExactly("Stufe 1", "Stufe 2");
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

package com.example.gaebviewer.application.editor;

import com.example.gaebviewer.application.gaeb.GaebImportService;
import com.example.gaebviewer.application.gaeb.GaebInfoTagReader;
import com.example.gaebviewer.application.gaeb.GaebHierarchyLevel;
import com.example.gaebviewer.domain.GaebAreaData;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentOzLevelEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorTextComplementEntity;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class EditorApplicationService {

    private final GaebImportService gaebImportService;
    private final GaebEditorPersistenceService persistenceService;
    private final GaebEditorSettingsService settingsService;

    public EditorApplicationService(GaebImportService gaebImportService,
                                    GaebEditorPersistenceService persistenceService,
                                    GaebEditorSettingsService settingsService) {
        this.gaebImportService = gaebImportService;
        this.persistenceService = persistenceService;
        this.settingsService = settingsService;
    }

    public GaebDocumentEntity importProject(byte[] gaebBytes, String fileName, boolean editable) {
        var project = gaebImportService.importGaeb(new ByteArrayInputStream(gaebBytes));
        return persistenceService.importDocument(gaebBytes, fileName, project, editable);
    }

    public GaebDocumentEntity createNewProject(NewLvCreationCommand command) {
        return persistenceService.createNewEmptyDocument(command);
    }

    public GaebDocumentEntity updateDocumentMetadata(UUID documentId, NewLvCreationCommand command) {
        requireDocument(documentId);
        return persistenceService.updateMetadata(documentId, command);
    }

    public GaebDocumentEntity updateDocumentMetadata(
            UUID documentId, NewLvCreationCommand command, Map<String, String> tagValues) {
        requireDocument(documentId);
        persistenceService.updateMetadata(documentId, command);
        return persistenceService.updateMetadataTags(documentId, tagValues);
    }

    @Transactional(readOnly = true)
    public List<GaebInfoTagReader.XmlRecord> loadMetadataRecords(UUID documentId, String elementName) {
        return GaebInfoTagReader.readRecords(requireDocument(documentId).getHierarchyContent(), elementName);
    }

    @Transactional(readOnly = true)
    public List<GaebInfoTagReader.XmlRecord> loadMetadataContexts(UUID documentId, String elementName) {
        return GaebInfoTagReader.readContainerContexts(
                requireDocument(documentId).getHierarchyContent(), elementName);
    }

    public GaebDocumentEntity createMetadataRecord(
            UUID documentId, String parentPath, String elementName, Map<String, String> values) {
        requireDocument(documentId);
        return persistenceService.createMetadataRecord(documentId, parentPath, elementName, values);
    }

    public GaebDocumentEntity updateMetadataRecord(
            UUID documentId, String recordPath, Map<String, String> values) {
        requireDocument(documentId);
        return persistenceService.updateMetadataRecord(documentId, recordPath, values);
    }

    public GaebDocumentEntity deleteMetadataRecord(UUID documentId, String recordPath) {
        requireDocument(documentId);
        return persistenceService.deleteMetadataRecord(documentId, recordPath);
    }

    @Transactional(readOnly = true)
    public Optional<GaebDocumentEntity> loadDocument(UUID documentId) {
        return persistenceService.loadDocument(documentId);
    }

    @Transactional(readOnly = true)
    public List<GaebDocumentEntity> loadProjects() {
        return persistenceService.loadProjects();
    }

    @Transactional(readOnly = true)
    public List<GaebEditorPositionEntity> loadPositions(UUID documentId) {
        return persistenceService.loadPositions(documentId);
    }

    @Transactional(readOnly = true)
    public Optional<GaebEditorPositionEntity> loadPosition(UUID positionId) {
        return persistenceService.loadPosition(positionId);
    }

    @Transactional(readOnly = true)
    public List<GaebEditorTextComplementEntity> loadTextComplements(UUID positionId) {
        return persistenceService.loadTextComplements(positionId);
    }

    @Transactional(readOnly = true)
    public List<GaebDocumentOzLevelEntity> loadOzLevels(UUID documentId) {
        return persistenceService.loadOzLevels(documentId);
    }

    @Transactional(readOnly = true)
    public List<GaebHierarchyLevel> loadHierarchyLevels(UUID documentId) {
        return persistenceService.loadHierarchyLevels(documentId);
    }

    public void updateHierarchyLevel(UUID documentId, int levelNo, String label, int digits, boolean numeric) {
        persistenceService.updateHierarchyLevel(documentId, levelNo, label, digits, numeric);
    }

    public void deleteHierarchyLevel(UUID documentId, int levelNo) {
        persistenceService.deleteHierarchyLevel(documentId, levelNo);
    }

    public GaebDocumentEntity setEditableMode(UUID documentId, boolean editable) {
        return persistenceService.updateEditableMode(documentId, editable);
    }

    public GaebEditorPositionEntity createPosition(UUID documentId, PositionCreateCommand command) {
        return createPosition(documentId, null, command);
    }

    public GaebEditorPositionEntity createPosition(
            UUID documentId, UUID referencePositionId, PositionCreateCommand command) {
        requireDocument(documentId);
        GaebEditorPositionEntity created = persistenceService.createPosition(
                documentId,
                referencePositionId,
                command.oz(),
                command.quantity(),
                command.unit(),
                command.shortText(),
                command.longText(),
                command.unitPrice()
        );
        if (command.textAddition() != null) {
            persistenceService.upsertTextComplement(created.getId(), command.textAddition());
        }
        return created;
    }

    public GaebEditorPositionEntity updatePosition(UUID documentId, UUID positionId, PositionUpdateCommand command) {
        GaebDocumentEntity document = requireDocument(documentId);
        GaebEditorPositionEntity existing = requirePositionForProject(positionId, documentId);

        if (existing.isHierarchyStage()) {
            if (command.quantity() != null || command.unit() != null || command.unitPrice() != null
                    || command.textAddition() != null || command.internalUnitProvided()
                    || command.internalServiceProvided()) {
                throw new IllegalArgumentException("Only hierarchy stage text can be changed");
            }
            persistenceService.updateHierarchyStageText(positionId, command.shortText());
            return requirePositionForProject(positionId, documentId);
        }

        if (document.isEditable()) {
            persistenceService.updatePosition(
                    positionId,
                    fallback(command.oz(), existing.getPositionNumber()),
                    fallback(command.shortText(), existing.getShortText()),
                    fallback(command.longText(), existing.getLongText()),
                    command.quantity() == null ? existing.getQuantity() : command.quantity(),
                    fallback(command.unit(), existing.getUnit()),
                    command.unitPrice() == null ? existing.getUnitPrice() : command.unitPrice()
            );
        } else {
            if (command.oz() != null || command.quantity() != null || command.unit() != null
                    || command.shortText() != null || command.longText() != null) {
                throw new IllegalStateException("Only unitPrice and textAddition can be changed for non-editable LV");
            }
            if (command.unitPrice() != null) {
                persistenceService.updateUnitPrice(positionId, command.unitPrice());
            }
        }

        if (command.internalUnitProvided()) {
            persistenceService.updateInternalUnit(positionId, command.internalUnit());
        }
        if (command.internalServiceProvided()) {
            var service = settingsService.findInternalServiceByNumber(command.internalServiceNumber());
            if (service != null && !service.getId().equals(existing.getInternalServiceId())) {
                if (settingsService.loadInternalServices().stream()
                        .noneMatch(candidate -> candidate.getId().equals(service.getId()))) {
                    throw new IllegalArgumentException("Neue Zuordnungen sind nur aus dem Stamm-LV möglich.");
                }
                if (command.unitPrice() == null && service.getUnitPrice() != null) {
                    persistenceService.updateUnitPrice(positionId, service.getUnitPrice());
                }
            }
            persistenceService.updateInternalServiceNumber(positionId, command.internalServiceNumber());
            persistenceService.updateInternalServiceId(positionId, service == null ? null : service.getId());
        }
        if (command.textAddition() != null) {
            persistenceService.upsertTextComplement(positionId, command.textAddition());
        }
        return requirePositionForProject(positionId, documentId);
    }

    public void deletePosition(UUID documentId, UUID positionId) {
        requirePositionForProject(positionId, documentId);
        persistenceService.deletePosition(positionId);
    }

    @Transactional(readOnly = true)
    public int countPositionDescendants(UUID documentId, UUID positionId) {
        requirePositionForProject(positionId, documentId);
        return persistenceService.countPositionDescendants(positionId);
    }

    public boolean movePosition(UUID documentId, UUID positionId, int direction) {
        requirePositionForProject(positionId, documentId);
        return persistenceService.movePosition(positionId, direction);
    }

    public GaebEditorPositionEntity insertEmptyPositionAfter(
            UUID documentId, UUID positionId, String positionNumber) {
        requirePositionForProject(positionId, documentId);
        return persistenceService.insertEmptyPositionAfter(positionId, positionNumber);
    }

    public List<GaebEditorPositionEntity> createHierarchyStages(
            UUID documentId, UUID referencePositionId, List<HierarchyStageCreateCommand> commands) {
        requireDocument(documentId);
        if (referencePositionId != null) {
            requirePositionForProject(referencePositionId, documentId);
        }

        return persistenceService.createHierarchyStages(documentId, referencePositionId, commands);
    }

    public GaebEditorPositionEntity createArea(UUID documentId, UUID parentId, AreaCreateCommand command) {
        return persistenceService.createArea(documentId, parentId, command);
    }

    @Transactional(readOnly = true)
    public java.util.Map<Integer, java.util.Set<Integer>> usedAlternativeNumbers(UUID documentId) {
        return persistenceService.usedAlternativeNumbers(documentId);
    }

    public GaebAreaData areaData(GaebEditorPositionEntity position) {
        return persistenceService.areaData(position);
    }

    public void removeAreaDiscount(UUID documentId, UUID positionId) {
        persistenceService.removeAreaDiscount(documentId, positionId);
    }

    public GaebDocumentOzLevelEntity addOzLevel(
            UUID documentId, String label, int digits, int step, String fillCharacter, boolean numeric) {
        requireDocument(documentId);
        return persistenceService.addOzLevel(documentId, label, digits, step, fillCharacter, numeric);
    }

    public GaebEditorPositionEntity updateHierarchyStageText(UUID documentId, UUID positionId, String text) {
        requirePositionForProject(positionId, documentId);
        return persistenceService.updateHierarchyStageText(positionId, text);
    }

    public GaebEditorPositionEntity copyPosition(UUID documentId, UUID positionId, String newOz) {
        requirePositionForProject(positionId, documentId);
        return persistenceService.copyPosition(positionId, newOz);
    }

    @Transactional(readOnly = true)
    public String generateNextOz(UUID documentId, String parentOz, Integer level, Integer startValue) {
        return persistenceService.generateNextOz(documentId, parentOz, level, startValue);
    }

    @Transactional(readOnly = true)
    public String generateNextOz(
            UUID documentId, String parentOz, Integer level, Integer startValue, Integer boqIndex) {
        return persistenceService.generateNextOz(documentId, parentOz, level, startValue, boqIndex);
    }

    @Transactional(readOnly = true)
    public byte[] exportOriginalBytes(UUID documentId) {
        return persistenceService.exportOriginalBytes(documentId);
    }

    private GaebDocumentEntity requireDocument(UUID documentId) {
        return persistenceService.loadDocument(documentId)
                .orElseThrow(() -> new EntityNotFoundException("No GAEB document found for id " + documentId));
    }

    private GaebEditorPositionEntity requirePositionForProject(UUID positionId, UUID projectId) {
        GaebEditorPositionEntity position = persistenceService.loadPosition(positionId)
                .orElseThrow(() -> new EntityNotFoundException("No GAEB editor position found for id " + positionId));
        if (!position.getDocument().getId().equals(projectId)) {
            throw new IllegalArgumentException("Position does not belong to project");
        }
        return position;
    }

    private String fallback(String candidate, String existing) {
        return candidate == null ? existing : candidate;
    }
}

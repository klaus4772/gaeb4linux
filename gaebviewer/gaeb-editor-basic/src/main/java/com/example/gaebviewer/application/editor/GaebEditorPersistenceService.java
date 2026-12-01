package com.example.gaebviewer.application.editor;

import com.example.gaebviewer.domain.GaebBoQ;
import com.example.gaebviewer.domain.GaebAreaData;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.gaebviewer.domain.GaebPosition;
import com.example.gaebviewer.domain.GaebProject;
import com.example.gaebviewer.domain.GaebTextComplement;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentOzLevelEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentOzLevelRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionExtraEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionExtraRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorTextComplementEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorTextComplementRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.SettingOptionKey;
import com.example.gaebviewer.infrastructure.gaeb.GaebXmlParser;
import com.example.gaebviewer.application.gaeb.GaebExportService;
import com.example.gaebviewer.application.gaeb.GaebHierarchyLevel;
import com.example.gaebviewer.application.gaeb.GaebInfoTagReader;
import com.example.gaebviewer.application.gaeb.GaebTextValidation;
import com.example.gaebviewer.application.gaeb.GaebAreaValidation;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Persists an imported GAEB file for editing: the original bytes go into
 * {@link GaebDocumentEntity} untouched, while positions are copied into an editable,
 * structured mirror ({@link GaebEditorPositionEntity}) that large-scale editor operations
 * (text/quantity/unit changes, deletion, renumbering, copying) work against.
 */
@Service
@Transactional
public class GaebEditorPersistenceService {

    private final GaebDocumentRepository documentRepository;
    private final GaebEditorPositionRepository positionRepository;
    private final GaebEditorTextComplementRepository textComplementRepository;
    private final GaebEditorPositionExtraRepository positionExtraRepository;
    private final GaebDocumentOzLevelRepository ozLevelRepository;
    private final ProjectNumberService projectNumberService;
    private final GaebEditorSettingsService settingsService;
    private final OzFormattingService ozFormattingService;
    private final GaebXmlParser gaebXmlParser;
    private final GaebExportService gaebExportService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public GaebEditorPersistenceService(GaebDocumentRepository documentRepository,
                                         GaebEditorPositionRepository positionRepository,
                                         GaebEditorTextComplementRepository textComplementRepository,
                                         GaebEditorPositionExtraRepository positionExtraRepository,
                                         GaebDocumentOzLevelRepository ozLevelRepository,
                                         ProjectNumberService projectNumberService,
                                         GaebEditorSettingsService settingsService,
                                         OzFormattingService ozFormattingService,
                                         GaebXmlParser gaebXmlParser,
                                         GaebExportService gaebExportService) {
        this.documentRepository = documentRepository;
        this.positionRepository = positionRepository;
        this.textComplementRepository = textComplementRepository;
        this.positionExtraRepository = positionExtraRepository;
        this.ozLevelRepository = ozLevelRepository;
        this.projectNumberService = projectNumberService;
        this.settingsService = settingsService;
        this.ozFormattingService = ozFormattingService;
        this.gaebXmlParser = gaebXmlParser;
        this.gaebExportService = gaebExportService;
    }

    public GaebDocumentEntity importDocument(byte[] originalContent, String originalFilename, GaebProject project) {
        return importDocument(originalContent, originalFilename, project, true);
    }

    public GaebDocumentEntity importDocument(byte[] originalContent,
                                             String originalFilename,
                                             GaebProject project,
                                             boolean editable) {
        Instant now = Instant.now();
        String projectNumber = projectNumberService.nextProjectNumber();
        List<NewLvOzLevelCommand> inferredOzLevels = inferOzLevels(project);
        GaebDocumentEntity document = new GaebDocumentEntity(
                UUID.randomUUID(),
                projectNumber,
                "upload",
                editable,
                originalFilename == null ? "working.xml" : (originalFilename + ".working"),
                originalFilename,
                project.getGaebVersion(),
                project.getCurrencyCode(),
                project.getName(),
                GaebInfoTagReader.readProjectFields(originalContent).stream()
                        .filter(field -> "PrjID".equals(field.name()))
                        .map(GaebInfoTagReader.ProjectField::value)
                        .findFirst().orElse(""),
                project.getName(),
                null,
                "1",
                null,
                null,
                null,
                null,
                project.getCurrencyCode(),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                inferredOzLevels.size(),
                originalContent,
                sha256Hex(originalContent),
                now);
        documentRepository.save(document);
        persistOzLevels(document, inferredOzLevels);

        int sortOrder = 0;
        List<GaebBoQ> boqs = project.getBoqs();
        for (int boqIndex = 0; boqIndex < boqs.size(); boqIndex++) {
            GaebBoQ boq = boqs.get(boqIndex);
            for (GaebPosition position : boq.getPositions()) {
                GaebEditorPositionEntity entity = new GaebEditorPositionEntity(
                        UUID.randomUUID(),
                        document,
                        boqIndex,
                        boq.getTitle(),
                        sortOrder++,
                        position.getNumber(),
                        position.getShortText(),
                        position.getLongText(),
                        position.getQuantity(),
                        position.getUnit(),
                        position.getUnitPrice(),
                        now);
                entity.setOriginalPositionNumber(position.getOriginalNumber() == null
                        ? position.getNumber()
                        : position.getOriginalNumber());
                entity.setHierarchyStage(position.isHierarchyStage());
                positionRepository.save(entity);

                for (GaebTextComplement complement : position.getBidderTextComplements()) {
                    textComplementRepository.save(new GaebEditorTextComplementEntity(
                            UUID.randomUUID(),
                            entity,
                            complement.getMarkLabel(),
                            complement.getCaption(),
                            complement.getBody(),
                            complement.getPlaceholder(),
                            complement.getTail(),
                            complement.isRequired()));
                }
            }
        }

        return document;
    }

    public GaebDocumentEntity createNewEmptyDocument(String projectName) {
        return createNewEmptyDocument(new NewLvCreationCommand(
                projectName,
                null,
                "1",
                null,
                null,
                null,
                null,
                "EUR",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(new NewLvOzLevelCommand(1, "Ebene 1", 4, 1, "0"))
        ));
    }

    public GaebDocumentEntity createNewEmptyDocument(NewLvCreationCommand command) {
        List<NewLvOzLevelCommand> ozLevels = command.ozLevels() == null ? List.of() : command.ozLevels();
        validateOzStructure(ozLevels);
        validateConfiguredSelections(command);

        UUID documentId = UUID.randomUUID();
        String projectNumber = projectNumberService.nextProjectNumber();
        Map<String, String> projectTags = new LinkedHashMap<>();
        projectTags.put("NamePrj", command.namePrj());
        projectTags.put("LblPrj", command.lblPrj());
        projectTags.put("BidCommPerm", "Yes");
        projectTags.put("AlterBidPerm", "Yes");
        Map<String, String> awardTags = new LinkedHashMap<>();
        awardTags.put("Cat", command.cat());
        awardTags.put("Cur", normalizeOrDefault(command.cur(), "EUR"));
        awardTags.put("CurLbl", command.curLbl());
        awardTags.put("BidDate", command.bidDate() == null ? null : command.bidDate().toString());
        awardTags.put("OpenDate", command.openDate() == null ? null : command.openDate().toString());
        awardTags.put("OpenTime", command.openTime() == null ? null : command.openTime().toString());
        awardTags.put("EvalEnd", command.evalEnd() == null ? null : command.evalEnd().toString());
        awardTags.put("SubmLoc", command.submLoc());
        awardTags.put("CnstStart", command.cnstStart() == null ? null : command.cnstStart().toString());
        awardTags.put("CnstEnd", command.cnstEnd() == null ? null : command.cnstEnd().toString());
        awardTags.put("ContrNo", command.contrNo());
        awardTags.put("ContrDate", command.contrDate() == null ? null : command.contrDate().toString());
        awardTags.put("WarrDur", command.warrDur());
        awardTags.put("WarrUnit", command.warrUnit());
        byte[] emptyGaebContent = GaebInfoTagReader.initializeNewProject(
                "<GAEB/>".getBytes(StandardCharsets.UTF_8), projectTags, awardTags);
        Instant now = Instant.now();
        String boqId = normalizeOrDefault(command.boqId(), "1");

        GaebDocumentEntity document = new GaebDocumentEntity(
                documentId,
                projectNumber,
                "created",
                true,
                projectNumber + "-working.xml",
                null,
                null,
                normalizeOrDefault(command.cur(), "EUR"),
                normalizeOrDefault(command.namePrj(), projectNumber),
                null,
                command.namePrj(),
                command.lblPrj(),
                boqId,
                command.name(),
                command.lblBoq(),
                command.ownerId(),
                command.constructionSiteId(),
                command.cur(),
                command.curLbl(),
                command.cpvCode(),
                command.bidDate(),
                command.openDate(),
                command.openTime(),
                command.cnstStart(),
                command.cnstEnd(),
                command.evalEnd(),
                command.submLoc(),
                command.warrDur(),
                command.warrUnit(),
                command.contrNo(),
                command.contrDate(),
                command.requesterId(),
                command.cat(),
                ozLevels.size(),
                emptyGaebContent,
                sha256Hex(emptyGaebContent),
                now);
        GaebDocumentEntity saved = documentRepository.save(document);
        persistOzLevels(saved, ozLevels);
        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<GaebDocumentEntity> loadDocument(UUID documentId) {
        return documentRepository.findById(documentId);
    }

    public GaebDocumentEntity updateEditableMode(UUID documentId, boolean editable) {
        GaebDocumentEntity document = documentRepository.findById(documentId)
                .orElseThrow(() -> new EntityNotFoundException("No GAEB document found for id " + documentId));
        document.setEditable(editable);
        return document;
    }

    public GaebDocumentEntity updateMetadata(UUID documentId, NewLvCreationCommand command) {
        List<NewLvOzLevelCommand> ozLevels = command.ozLevels() == null ? List.of() : command.ozLevels();
        validateOzStructure(ozLevels);

        GaebDocumentEntity document = requireDocument(documentId);
        document.updateMetadata(
                command.namePrj(),
                command.lblPrj(),
                normalizeOrDefault(command.boqId(), "1"),
                command.name(),
                command.lblBoq(),
                command.ownerId(),
                command.constructionSiteId(),
                command.cur(),
                command.curLbl(),
                command.cpvCode(),
                command.bidDate(),
                command.openDate(),
                command.openTime(),
                command.cnstStart(),
                command.cnstEnd(),
                command.evalEnd(),
                command.submLoc(),
                command.warrDur(),
                command.warrUnit(),
                command.contrNo(),
                command.contrDate(),
                command.requesterId(),
                command.cat(),
                ozLevels.size());

        ozLevelRepository.deleteAll(ozLevelRepository.findByDocumentIdOrderByLevelNoAsc(documentId));
        persistOzLevels(document, ozLevels);
        return document;
    }

    public GaebDocumentEntity updateMetadataTags(UUID documentId, Map<String, String> values) {
        GaebDocumentEntity document = requireDocument(documentId);
        document.setHierarchyContent(GaebInfoTagReader.updateValues(document.getHierarchyContent(), values));
        document.setPrjId(GaebInfoTagReader.readProjectFields(document.getHierarchyContent()).stream()
                .filter(field -> "PrjID".equals(field.name()))
                .map(GaebInfoTagReader.ProjectField::value)
                .findFirst().orElse(""));
        return document;
    }

    public GaebDocumentEntity createMetadataRecord(
            UUID documentId, String parentPath, String elementName, Map<String, String> values) {
        GaebDocumentEntity document = requireDocument(documentId);
        document.setHierarchyContent(GaebInfoTagReader.createRecord(
                document.getHierarchyContent(), parentPath, elementName, values));
        return document;
    }

    public GaebDocumentEntity updateMetadataRecord(
            UUID documentId, String recordPath, Map<String, String> values) {
        GaebDocumentEntity document = requireDocument(documentId);
        document.setHierarchyContent(GaebInfoTagReader.updateRecord(
                document.getHierarchyContent(), recordPath, values));
        return document;
    }

    public GaebDocumentEntity deleteMetadataRecord(UUID documentId, String recordPath) {
        GaebDocumentEntity document = requireDocument(documentId);
        document.setHierarchyContent(GaebInfoTagReader.deleteRecord(
                document.getHierarchyContent(), recordPath));
        return document;
    }

    public GaebDocumentOzLevelEntity addOzLevel(
            UUID documentId, String label, int digits, int step, String fillCharacter, boolean numeric) {
        GaebDocumentEntity document = requireDocument(documentId);
        if (!document.isEditable()) {
            throw new IllegalStateException("Hierarchy levels can only be added for editable LV");
        }
        List<GaebDocumentOzLevelEntity> levels = loadOzLevels(documentId);
        if (label != null) {
            GaebTextValidation.requireHierarchyLabelCharacters(label);
        }
        if (digits < 1 || step < 1) {
            throw new IllegalArgumentException("digits and step must be >= 1");
        }
        if (label != null && label.length() > 40) {
            throw new IllegalArgumentException("Die Stufenbezeichnung darf höchstens 40 Zeichen enthalten.");
        }
        int nextLevelNo = levels.size() + 1;
        String normalizedLabel = label == null || label.isBlank()
                ? OzFormattingService.defaultLevelLabel(nextLevelNo)
                : label.trim();
        int levelNo = gaebExportService.hierarchyInsertionLevel(document.getHierarchyContent());
        byte[] hierarchyContent = gaebExportService.addHierarchyLevel(
                document.getHierarchyContent(), normalizedLabel, digits, numeric);
        levels.stream().filter(level -> level.getLevelNo() >= levelNo)
                .sorted(Comparator.comparingInt(GaebDocumentOzLevelEntity::getLevelNo).reversed())
                .forEach(level -> {
                    level.setLevelNo(level.getLevelNo() + 1);
                    ozLevelRepository.saveAndFlush(level);
                });
        GaebDocumentOzLevelEntity entity = ozLevelRepository.save(new GaebDocumentOzLevelEntity(
                UUID.randomUUID(), document, levelNo, normalizedLabel, digits, step, fillCharacter));
        document.setHierarchyContent(hierarchyContent);
        document.setHierarchyLevelCount(Math.max(document.getHierarchyLevelCount() + 1, levelNo));
        return entity;
    }

    @Transactional(readOnly = true)
    public List<GaebHierarchyLevel> loadHierarchyLevels(UUID documentId) {
        return gaebExportService.readHierarchyLevels(requireDocument(documentId).getHierarchyContent());
    }

    public void updateHierarchyLevel(UUID documentId, int levelNo, String label, int digits, boolean numeric) {
        GaebDocumentEntity document = requireEditableHierarchyDocument(documentId);
        requireHierarchyLevel(document, levelNo);
        for (GaebEditorPositionEntity position : loadPositions(documentId)) {
            String number = position.getPositionNumber();
            if (number == null || pathDepth(number) < levelNo) {
                continue;
            }
            String segment = number.split("\\.")[levelNo - 1];
            if (segment.length() > digits || (numeric && !segment.matches("[0-9]+"))) {
                throw new IllegalArgumentException(
                        "Die vorhandene Ordnungszahl " + number + " passt nicht zur geänderten Stufe.");
            }
        }
        byte[] content = gaebExportService.updateHierarchyLevel(
                document.getHierarchyContent(), levelNo, label, digits, numeric);
        List<GaebDocumentOzLevelEntity> levels = loadOzLevels(documentId);
        Optional<GaebDocumentOzLevelEntity> existing = levels.stream()
                .filter(level -> level.getLevelNo() == levelNo)
                .findFirst();
        if (existing.isPresent()) {
            existing.get().updateDefinition(label, digits);
        } else {
            ozLevelRepository.save(new GaebDocumentOzLevelEntity(
                    UUID.randomUUID(), document, levelNo, label, digits, 1, "0"));
            document.setHierarchyLevelCount(Math.max(document.getHierarchyLevelCount(), levelNo));
        }
        document.setHierarchyContent(content);
    }

    public void deleteHierarchyLevel(UUID documentId, int levelNo) {
        GaebDocumentEntity document = requireEditableHierarchyDocument(documentId);
        requireHierarchyLevel(document, levelNo);
        boolean used = loadPositions(documentId).stream()
                .map(GaebEditorPositionEntity::getPositionNumber)
                .anyMatch(number -> number != null && pathDepth(number) >= levelNo);
        if (used) {
            throw new IllegalStateException(
                    "Die Stufe kann nicht gelöscht werden, solange dort oder darunter Positionen oder Gruppen vorhanden sind.");
        }
        byte[] content = gaebExportService.deleteHierarchyLevel(document.getHierarchyContent(), levelNo);
        List<GaebDocumentOzLevelEntity> levels = loadOzLevels(documentId);
        Optional<GaebDocumentOzLevelEntity> removed = levels.stream()
                .filter(level -> level.getLevelNo() == levelNo).findFirst();
        removed.ifPresent(level -> {
            ozLevelRepository.delete(level);
            ozLevelRepository.flush();
        });
        levels.stream().filter(level -> level.getLevelNo() > levelNo)
                .sorted(Comparator.comparingInt(GaebDocumentOzLevelEntity::getLevelNo))
                .forEach(level -> {
                    level.setLevelNo(level.getLevelNo() - 1);
                    ozLevelRepository.saveAndFlush(level);
                });
        document.setHierarchyContent(content);
        document.setHierarchyLevelCount(levels.stream()
                .filter(level -> removed.isEmpty() || level != removed.get())
                .mapToInt(GaebDocumentOzLevelEntity::getLevelNo).max().orElse(0));
    }

    private GaebDocumentEntity requireEditableHierarchyDocument(UUID documentId) {
        GaebDocumentEntity document = requireDocument(documentId);
        if (!document.isEditable()) {
            throw new IllegalStateException("Hierarchiestufen können nur in einem änderbaren LV bearbeitet werden.");
        }
        return document;
    }

    private void requireHierarchyLevel(GaebDocumentEntity document, int levelNo) {
        if (gaebExportService.readHierarchyLevels(document.getHierarchyContent()).stream()
                .noneMatch(level -> level.levelNo() == levelNo)) {
            throw new IllegalArgumentException("Die Hierarchiestufe " + levelNo + " wurde nicht gefunden.");
        }
    }

    @Transactional(readOnly = true)
    public List<GaebDocumentEntity> loadProjects() {
        return documentRepository.findAllByOrderByImportedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<GaebDocumentOzLevelEntity> loadOzLevels(UUID documentId) {
        return ozLevelRepository.findByDocumentIdOrderByLevelNoAsc(documentId);
    }

    public List<GaebEditorPositionEntity> loadPositions(UUID documentId) {
        List<GaebEditorPositionEntity> positions =
                positionRepository.findByDocumentIdAndDeletedFalseOrderBySortOrderAsc(documentId);
        restoreLegacyElementTypes(documentId, positions);
        return positions;
    }

    @Transactional(readOnly = true)
    public Optional<GaebEditorPositionEntity> loadPosition(UUID positionId) {
        return positionRepository.findById(positionId);
    }

    @Transactional(readOnly = true)
    public String generateNextOz(UUID documentId, String parentOz, Integer level, Integer startValue) {
        return generateNextOz(documentId, parentOz, level, startValue, null);
    }

    @Transactional(readOnly = true)
    public String generateNextOz(
            UUID documentId, String parentOz, Integer level, Integer startValue, Integer boqIndex) {
        requireDocument(documentId);
        List<GaebDocumentOzLevelEntity> levels = loadOzLevels(documentId);
        if (levels.isEmpty()) {
            throw new IllegalStateException("No OZ structure configured for this project");
        }

        String normalizedParent = normalizeParentOz(parentOz);
        int targetLevel = level != null
                ? level
                : (normalizedParent == null ? 1 : normalizedParent.split("\\.").length + 1);
        if (targetLevel < 1) {
            throw new IllegalArgumentException("level must be >= 1");
        }
        int normalizedStart = startValue == null ? 1 : startValue;
        if (normalizedStart < 1) {
            throw new IllegalArgumentException("startValue must be >= 1");
        }

        GaebDocumentOzLevelEntity levelConfig = levels.stream()
                .filter(v -> v.getLevelNo() == targetLevel)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No OZ level configuration found for level " + targetLevel));

        Integer maxValue = null;
        for (GaebEditorPositionEntity position : loadPositions(documentId)) {
            if (boqIndex != null && position.getBoqIndex() != boqIndex) {
                continue;
            }
            String oz = position.getPositionNumber();
            if (oz == null || !matchesParentAndLevel(oz, normalizedParent, targetLevel)) {
                continue;
            }
            int parsed = parseNumericSegment(getSegmentAtLevel(oz, targetLevel));
            if (parsed < 0) {
                continue;
            }
            if (maxValue == null || parsed > maxValue) {
                maxValue = parsed;
            }
        }

        int next = maxValue == null ? normalizedStart : maxValue + levelConfig.getStep();
        String formattedSegment = ozFormattingService.formatLevelValue(
                next, levelConfig.getDigits(), levelConfig.getFillCharacter() == null ? "" : levelConfig.getFillCharacter());
        return normalizedParent == null ? formattedSegment : normalizedParent + "." + formattedSegment;
    }

    @Transactional(readOnly = true)
    public byte[] exportOriginalBytes(UUID documentId) {
        return documentRepository.findById(documentId)
                .map(GaebDocumentEntity::getOriginalContent)
                .orElseThrow(() -> new EntityNotFoundException("No GAEB document found for id " + documentId));
    }

    public GaebEditorPositionEntity updateText(UUID positionId, String shortText, String longText) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        requireEditable(position);
        position.setShortText(shortText);
        position.setLongText(longText);
        return position;
    }

    public GaebEditorPositionEntity updateHierarchyStageText(UUID positionId, String text) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        requireEditable(position);
        if (!position.isHierarchyStage()) {
            throw new IllegalArgumentException("The selected entry is not a hierarchy stage");
        }
        if (position.getAreaData() != null) {
            GaebTextValidation.requireAreaLabel(text);
        }
        position.setShortText(text);
        position.setLongText(null);
        return position;
    }

    public GaebEditorPositionEntity updateQuantityAndUnit(UUID positionId, BigDecimal quantity, String unit) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        requireEditable(position);
        position.setQuantity(quantity);
        position.setUnit(unit);
        return position;
    }

    public GaebEditorPositionEntity updateUnitPrice(UUID positionId, BigDecimal unitPrice) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        position.setUnitPrice(unitPrice);
        return position;
    }

    public GaebEditorPositionEntity updateInternalUnit(UUID positionId, String internalUnit) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        position.setInternalUnit(internalUnit);
        return position;
    }

    public GaebEditorPositionEntity updateInternalServiceNumber(UUID positionId, String internalServiceNumber) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        position.setInternalServiceNumber(internalServiceNumber);
        return position;
    }

    public void updateInternalServiceId(UUID positionId, UUID internalServiceId) {
        requirePosition(positionId).setInternalServiceId(internalServiceId);
    }

    public GaebEditorPositionEntity renumberPosition(UUID positionId, String newPositionNumber) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        requireEditable(position);
        position.setPositionNumber(newPositionNumber);
        return position;
    }

    /**
     * Convenience method for editor UIs that let a user change several fields of a
     * position at once and commit them with a single "Save" action.
     */
    public GaebEditorPositionEntity updatePosition(UUID positionId,
                                                    String positionNumber,
                                                    String shortText,
                                                    String longText,
                                                    BigDecimal quantity,
                                                    String unit,
                                                    BigDecimal unitPrice) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        requireEditable(position);
        requireNonEmptyOz(positionNumber);
        position.setPositionNumber(positionNumber);
        position.setShortText(shortText);
        position.setLongText(longText);
        position.setQuantity(quantity);
        position.setUnit(unit);
        position.setUnitPrice(unitPrice);
        return position;
    }

    public void deletePosition(UUID positionId) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        requireEditable(position);
        for (GaebEditorPositionEntity descendant : findDescendants(position)) {
            descendant.setDeleted(true);
        }
        position.setDeleted(true);
    }

    public int countPositionDescendants(UUID positionId) {
        return findDescendants(requirePosition(positionId)).size();
    }

    public boolean movePosition(UUID positionId, int direction) {
        if (direction != -1 && direction != 1) {
            throw new IllegalArgumentException("Direction must be -1 or 1");
        }
        GaebEditorPositionEntity position = requirePosition(positionId);
        requireEditable(position);
        List<GaebEditorPositionEntity> siblings = loadPositions(position.getDocument().getId()).stream()
                .filter(candidate -> candidate.getBoqIndex() == position.getBoqIndex())
                .filter(candidate -> candidate.isHierarchyStage() == position.isHierarchyStage())
                .filter(candidate -> Objects.equals(parentNumber(candidate.getPositionNumber()),
                        parentNumber(position.getPositionNumber())))
                .toList();
        int index = siblings.indexOf(position);
        int adjacentIndex = index + direction;
        if (index < 0 || adjacentIndex < 0 || adjacentIndex >= siblings.size()) {
            return false;
        }
        GaebEditorPositionEntity adjacent = siblings.get(adjacentIndex);
        int sortOrder = position.getSortOrder();
        position.setSortOrder(adjacent.getSortOrder());
        adjacent.setSortOrder(sortOrder);
        return true;
    }

    public boolean movePositionUp(UUID positionId) {
        return movePosition(positionId, -1);
    }

    public boolean movePositionDown(UUID positionId) {
        return movePosition(positionId, 1);
    }

    public GaebEditorPositionEntity copyPosition(UUID positionId, String newPositionNumber) {
        GaebEditorPositionEntity source = requirePosition(positionId);
        requireEditable(source);
        if (source.getAreaData() != null) {
            throw new IllegalStateException("Bereiche mit Bereichsangaben können nicht kopiert werden.");
        }
        requireNonEmptyOz(newPositionNumber);
        int nextSortOrder = openInsertionSlotAfter(source);

        GaebEditorPositionEntity copy = new GaebEditorPositionEntity(
                UUID.randomUUID(),
                source.getDocument(),
                source.getBoqIndex(),
                source.getBoqTitle(),
                nextSortOrder,
                newPositionNumber,
                source.getShortText(),
                source.getLongText(),
                source.getQuantity(),
                source.getUnit(),
                source.getUnitPrice(),
                Instant.now());
        copy.setOriginalPositionNumber(null);
        copy.setCopiedFromPositionId(source.getId());
        copy.setInternalUnit(source.getInternalUnit());
        copy.setInternalServiceNumber(source.getInternalServiceNumber());
        copy.setInternalServiceId(source.getInternalServiceId());
        copy.setHierarchyStage(source.isHierarchyStage());
        if (source.isHierarchyStage()) {
            copy.setLongText(null);
        }
        positionRepository.save(copy);

        if (!source.isHierarchyStage()) {
            for (GaebEditorTextComplementEntity complement : textComplementRepository.findByPositionId(source.getId())) {
                textComplementRepository.save(new GaebEditorTextComplementEntity(
                        UUID.randomUUID(),
                        copy,
                        complement.getMarkLabel(),
                        complement.getCaption(),
                        complement.getBody(),
                        complement.getPlaceholder(),
                        complement.getTail(),
                        complement.isRequired()));
            }
        }

        return copy;
    }

    public GaebEditorPositionEntity createPosition(UUID documentId,
                                                   String positionNumber,
                                                   BigDecimal quantity,
                                                   String unit,
                                                   String shortText,
                                                   String longText,
                                                   BigDecimal unitPrice) {
        return createPosition(documentId, null, positionNumber, quantity, unit, shortText, longText, unitPrice);
    }

    public GaebEditorPositionEntity createPosition(UUID documentId,
                                                   UUID referencePositionId,
                                                   String positionNumber,
                                                   BigDecimal quantity,
                                                   String unit,
                                                   String shortText,
                                                   String longText,
                                                   BigDecimal unitPrice) {
        GaebDocumentEntity document = documentRepository.findById(documentId)
                .orElseThrow(() -> new EntityNotFoundException("No GAEB document found for id " + documentId));
        if (!document.isEditable()) {
            throw new IllegalStateException("Positions can only be created for editable LV");
        }
        requireNonEmptyOz(positionNumber);
        GaebEditorPositionEntity reference = referencePositionId == null
                ? null
                : loadPosition(referencePositionId).orElseThrow(() ->
                        new EntityNotFoundException("No GAEB editor position found for id " + referencePositionId));
        if (reference != null && !reference.getDocument().getId().equals(documentId)) {
            throw new IllegalArgumentException("Position does not belong to project");
        }
        List<GaebEditorPositionEntity> siblings = loadPositions(documentId).stream()
                .filter(position -> reference == null || position.getBoqIndex() == reference.getBoqIndex())
                .filter(position -> !position.isHierarchyStage())
                .filter(position -> Objects.equals(parentNumber(position.getPositionNumber()),
                        parentNumber(positionNumber)))
                .toList();
        GaebEditorPositionEntity lastSibling = siblings.stream()
                .max(Comparator.comparingInt(GaebEditorPositionEntity::getSortOrder))
                .orElse(null);
        GaebEditorPositionEntity insertionAnchor = lastSibling != null ? lastSibling : reference;
        int nextSortOrder = insertionAnchor == null
                ? positionRepository.countByDocumentId(documentId)
                : openInsertionSlotAfter(insertionAnchor);
        GaebEditorPositionEntity created = new GaebEditorPositionEntity(
                UUID.randomUUID(),
                document,
                insertionAnchor == null ? 0 : insertionAnchor.getBoqIndex(),
                insertionAnchor == null ? "Leistungsverzeichnis" : insertionAnchor.getBoqTitle(),
                nextSortOrder,
                positionNumber,
                shortText,
                longText,
                quantity,
                unit,
                unitPrice,
                Instant.now());
        created.setOriginalPositionNumber(null);
        GaebEditorPositionEntity saved = positionRepository.save(created);
        return saved;
    }

    public List<GaebEditorPositionEntity> createHierarchyStages(
            UUID documentId, UUID referencePositionId, List<HierarchyStageCreateCommand> commands) {
        GaebDocumentEntity document = requireDocument(documentId);
        if (!document.isEditable()) {
            throw new IllegalStateException("Hierarchy stages can only be created for editable LV");
        }

        GaebEditorPositionEntity reference = referencePositionId == null
                ? null
                : loadPosition(referencePositionId).orElseThrow(() ->
                        new EntityNotFoundException("No GAEB editor position found for id " + referencePositionId));
        if (reference != null && !reference.getDocument().getId().equals(documentId)) {
            throw new IllegalArgumentException("Position does not belong to project");
        }
        int boqIndex = reference == null ? 0 : reference.getBoqIndex();
        String boqTitle = reference == null ? "Leistungsverzeichnis" : reference.getBoqTitle();
        List<HierarchyStageCreateCommand> orderedCommands = commands.stream()
                .sorted(Comparator.comparingInt(command -> pathDepth(command.positionNumber())))
                .toList();
        List<GaebEditorPositionEntity> result = new ArrayList<>();
        for (HierarchyStageCreateCommand command : orderedCommands) {
            String number = command.positionNumber() == null ? "" : command.positionNumber().trim();
            requireNonEmptyOz(number);
            if (pathDepth(number) > ozLevelRepository.findByDocumentIdOrderByLevelNoAsc(documentId).size()
                    && loadHierarchyLevels(documentId).stream()
                    .noneMatch(level -> level.levelNo() == pathDepth(number))) {
                throw new IllegalArgumentException("Hierarchy level does not exist for " + number);
            }
            if (loadPositions(documentId).stream()
                    .anyMatch(existing -> existing.getBoqIndex() == boqIndex
                            && number.equals(existing.getPositionNumber()))) {
                throw new IllegalArgumentException("A hierarchy entry already exists at " + number);
            }
            String parent = parentNumber(number);
            if (parent != null && loadPositions(documentId).stream()
                    .noneMatch(existing -> existing.getBoqIndex() == boqIndex
                            && existing.isHierarchyStage()
                            && parent.equals(existing.getPositionNumber()))) {
                throw new IllegalArgumentException("Missing parent hierarchy stage: " + parent);
            }
            String text = command.text() == null ? "" : command.text().trim();
            if (text.isEmpty()) {
                throw new IllegalArgumentException("Text must not be empty for hierarchy stage " + number);
            }
            List<GaebEditorPositionEntity> siblings = loadPositions(documentId).stream()
                    .filter(existing -> existing.getBoqIndex() == boqIndex && existing.isHierarchyStage())
                    .filter(existing -> Objects.equals(parentNumber(existing.getPositionNumber()), parent))
                    .toList();
            GaebEditorPositionEntity anchor = siblings.stream()
                    .max(Comparator.comparingInt(GaebEditorPositionEntity::getSortOrder))
                    .orElse(reference);
            int sortOrder = anchor == null
                    ? positionRepository.countByDocumentId(documentId)
                    : openInsertionSlotAfter(anchor);
            GaebEditorPositionEntity created = new GaebEditorPositionEntity(
                    UUID.randomUUID(), document, boqIndex, boqTitle, sortOrder, number,
                    text, null, null, null, null, Instant.now());
            created.setOriginalPositionNumber(null);
            created.setHierarchyStage(true);
            result.add(positionRepository.save(created));
        }
        return result;
    }

    public GaebAreaData areaData(GaebEditorPositionEntity position) {
        if (position.getAreaData() == null) {
            return null;
        }
        try {
            return objectMapper.readValue(position.getAreaData(), GaebAreaData.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Bereichsdaten können nicht gelesen werden.", e);
        }
    }

    public void removeAreaDiscount(UUID documentId, UUID positionId) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        if (!position.getDocument().getId().equals(documentId)) {
            throw new IllegalArgumentException("Der Bereich gehört nicht zu diesem LV.");
        }
        requireEditable(position);
        GaebAreaData data = areaData(position);
        if (data == null || data.discountPercent() == null) {
            throw new IllegalArgumentException("Dieser Bereich hat keinen Nachlass.");
        }
        try {
            position.setAreaData(objectMapper.writeValueAsString(new GaebAreaData(data.changeOrderNumber(),
                    data.changeOrderStatus(), data.alternativeGroup(), data.alternativeSerial(), data.accepted(), null)));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Bereichsdaten können nicht gespeichert werden.", e);
        }
    }

    public Map<Integer, java.util.Set<Integer>> usedAlternativeNumbers(UUID documentId) {
        GaebDocumentEntity document = requireDocument(documentId);
        List<GaebEditorPositionEntity> positions = loadPositions(documentId);
        java.util.Set<String> originalNumbers = positions.stream()
                .map(GaebEditorPositionEntity::getOriginalPositionNumber)
                .filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        Map<Integer, java.util.Set<Integer>> used =
                gaebExportService.readAlternativeNumbers(document.getHierarchyContent(), originalNumbers);
        for (GaebEditorPositionEntity position : positions) {
            GaebAreaData data = areaData(position);
            if (data != null && data.alternativeGroup() != null && data.alternativeSerial() != null) {
                used.computeIfAbsent(data.alternativeGroup(), key -> new java.util.HashSet<>())
                        .add(data.alternativeSerial());
            }
        }
        return used;
    }

    public GaebEditorPositionEntity createArea(UUID documentId, UUID parentId, AreaCreateCommand command) {
        GaebDocumentEntity document = requireEditableHierarchyDocument(documentId);
        GaebEditorPositionEntity parent = parentId == null ? null : requirePosition(parentId);
        if (parent != null && (!parent.getDocument().getId().equals(documentId) || !parent.isHierarchyStage()
                || parent.isDeleted())) {
            throw new IllegalArgumentException("Bitte einen vorhandenen übergeordneten Bereich auswählen.");
        }
        int depth = parent == null ? 1 : pathDepth(parent.getPositionNumber()) + 1;
        GaebHierarchyLevel level = loadHierarchyLevels(documentId).stream()
                .filter(item -> item.levelNo() == depth).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Für diese Hierarchiestufe ist keine Stufe angelegt."));
        String number = command.number() == null ? "" : command.number().trim();
        GaebTextValidation.requireAreaLabel(command.label());
        if (number.isEmpty() || number.length() > level.length()
                || !(level.numeric() ? number.matches("[0-9]+") : number.matches("[a-zA-Z0-9]+"))) {
            throw new IllegalArgumentException("Die OZ muss zur Stellenanzahl und OZ-Art der Stufe passen.");
        }
        String parentNumber = parent == null ? null : parent.getPositionNumber();
        for (GaebEditorPositionEntity existing : loadPositions(documentId)) {
            String existingNumber = existing.getPositionNumber();
            if (existingNumber == null || !Objects.equals(parentNumber(existingNumber), parentNumber)
                    || (parent != null && existing.getBoqIndex() != parent.getBoqIndex())) {
                continue;
            }
            String segment = existingNumber.substring(existingNumber.lastIndexOf('.') + 1);
            boolean equal = level.numeric() && segment.matches("[0-9]+")
                    ? new java.math.BigInteger(segment).equals(new java.math.BigInteger(number))
                    : segment.equals(number);
            if (equal) {
                throw new IllegalArgumentException("Diese Ordnungszahl ist in diesem Bereich bereits vergeben.");
            }
        }
        GaebAreaData data = command.data();
        GaebAreaValidation.requireValidData(data);
        if (data.alternativeGroup() != null) {
            if (usedAlternativeNumbers(documentId).getOrDefault(data.alternativeGroup(), java.util.Set.of())
                    .contains(data.alternativeSerial())) {
                throw new IllegalArgumentException("Diese Kombination aus Grund- und Seriennummer ist bereits vergeben.");
            }
        }
        String fullNumber = parentNumber == null ? number : parentNumber + "." + number;
        GaebEditorPositionEntity created = createHierarchyStages(documentId, parentId,
                List.of(new HierarchyStageCreateCommand(fullNumber, command.label()))).get(0);
        try {
            created.setAreaData(objectMapper.writeValueAsString(data));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Bereichsdaten können nicht gespeichert werden.", e);
        }
        return created;
    }

    public GaebEditorPositionEntity insertEmptyPositionAfter(UUID positionId, String positionNumber) {
        GaebEditorPositionEntity source = requirePosition(positionId);
        requireEditable(source);
        requireNonEmptyOz(positionNumber);
        int insertionOrder = openInsertionSlotAfter(source);
        GaebEditorPositionEntity inserted = new GaebEditorPositionEntity(
                UUID.randomUUID(),
                source.getDocument(),
                source.getBoqIndex(),
                source.getBoqTitle(),
                insertionOrder,
                positionNumber,
                null,
                null,
                null,
                null,
                null,
                Instant.now());
        inserted.setOriginalPositionNumber(null);
        GaebEditorPositionEntity saved = positionRepository.save(inserted);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<GaebEditorTextComplementEntity> loadTextComplements(UUID positionId) {
        requirePosition(positionId);
        return textComplementRepository.findByPositionId(positionId);
    }

    public GaebEditorTextComplementEntity upsertTextComplement(UUID positionId, String body) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        List<GaebEditorTextComplementEntity> existing = textComplementRepository.findByPositionId(positionId);
        if (!existing.isEmpty()) {
            GaebEditorTextComplementEntity first = existing.get(0);
            first.setBody(body);
            return first;
        }
        GaebEditorTextComplementEntity saved = textComplementRepository.save(new GaebEditorTextComplementEntity(
                UUID.randomUUID(),
                position,
                "TXT",
                "Textergänzung",
                body,
                null,
                null,
                false));
        return saved;
    }

    public GaebEditorPositionExtraEntity saveExtraInfo(UUID positionId, String note, String reviewStatus, String modifiedBy) {
        GaebEditorPositionEntity position = requirePosition(positionId);
        GaebEditorPositionExtraEntity extra = positionExtraRepository.findByPositionId(positionId)
                .orElseGet(() -> new GaebEditorPositionExtraEntity(UUID.randomUUID(), position));
        extra.setNote(note);
        extra.setReviewStatus(reviewStatus);
        extra.touch(modifiedBy, Instant.now());
        return positionExtraRepository.save(extra);
    }

    private GaebEditorPositionEntity requirePosition(UUID positionId) {
        return positionRepository.findById(positionId)
                .orElseThrow(() -> new EntityNotFoundException("No GAEB editor position found for id " + positionId));
    }

    private void requireEditable(GaebEditorPositionEntity position) {
        if (!position.getDocument().isEditable()) {
            throw new IllegalStateException("LV is not editable. Only unit price and text complements can be changed.");
        }
    }

    private void requireNonEmptyOz(String positionNumber) {
        if (positionNumber == null || positionNumber.trim().isEmpty()) {
            throw new IllegalArgumentException("OZ must not be empty");
        }
    }

    private List<GaebEditorPositionEntity> findDescendants(GaebEditorPositionEntity position) {
        String number = position.getPositionNumber();
        if (number == null || number.isBlank()) {
            return List.of();
        }
        String prefix = number + ".";
        return loadPositions(position.getDocument().getId()).stream()
                .filter(candidate -> candidate.getBoqIndex() == position.getBoqIndex())
                .filter(candidate -> candidate.getPositionNumber() != null
                        && candidate.getPositionNumber().startsWith(prefix))
                .toList();
    }

    private int openInsertionSlotAfter(GaebEditorPositionEntity source) {
        List<GaebEditorPositionEntity> positions = loadPositions(source.getDocument().getId());
        int insertionOrder = source.getSortOrder() + 1;
        for (GaebEditorPositionEntity candidate : positions) {
            if (candidate.getSortOrder() >= insertionOrder) {
                candidate.setSortOrder(candidate.getSortOrder() + 1);
            }
        }
        return insertionOrder;
    }

    private static String parentNumber(String positionNumber) {
        if (positionNumber == null) {
            return null;
        }
        int lastDot = positionNumber.lastIndexOf('.');
        return lastDot > 0 ? positionNumber.substring(0, lastDot) : null;
    }

    private static int pathDepth(String positionNumber) {
        return positionNumber == null || positionNumber.isBlank()
                ? 0
                : positionNumber.split("\\.").length;
    }

    private GaebDocumentEntity requireDocument(UUID documentId) {
        return documentRepository.findById(documentId)
                .orElseThrow(() -> new EntityNotFoundException("No GAEB document found for id " + documentId));
    }

    private void validateOzStructure(List<NewLvOzLevelCommand> levels) {
        if (levels.isEmpty()) {
            throw new IllegalArgumentException("hierarchyLevelCount must be >= 1");
        }
        for (NewLvOzLevelCommand level : levels) {
            if (level.digits() < 1) {
                throw new IllegalArgumentException("digits must be >= 1");
            }
            if (level.step() < 1) {
                throw new IllegalArgumentException("step must be >= 1");
            }
        }
    }

    private void validateConfiguredSelections(NewLvCreationCommand command) {
        validateOptionValue(SettingOptionKey.NAME, command.name(), "Name");
        validateOptionValue(SettingOptionKey.LBL_BOQ, command.lblBoq(), "LblBoQ");
        validateOptionValue(SettingOptionKey.CUR, command.cur(), "Cur");
        validateOptionValue(SettingOptionKey.CUR_LBL, command.curLbl(), "CurLbl");
        validateOptionValue(SettingOptionKey.CPV_CODE, command.cpvCode(), "CPVCode");
        validateOptionValue(SettingOptionKey.CAT, command.cat(), "Cat");
    }

    private void validateOptionValue(SettingOptionKey key, String value, String fieldName) {
        if (!settingsService.isAllowedOptionValue(key, value)) {
            throw new IllegalArgumentException(fieldName + " value is not allowed by settings: " + value);
        }
    }

    private void persistOzLevels(GaebDocumentEntity document, List<NewLvOzLevelCommand> levels) {
        List<GaebDocumentOzLevelEntity> entities = new ArrayList<>();
        for (NewLvOzLevelCommand level : levels) {
            entities.add(new GaebDocumentOzLevelEntity(
                    UUID.randomUUID(),
                    document,
                    level.level(),
                    level.label(),
                    level.digits(),
                    level.step(),
                    level.fillCharacter()
            ));
        }

        ozLevelRepository.saveAll(entities);
    }

    private List<NewLvOzLevelCommand> inferOzLevels(GaebProject project) {
        List<String[]> positionSegments = project.getBoqs().stream()
                .flatMap(boq -> boq.getPositions().stream())
                .map(GaebPosition::getNumber)
                .filter(number -> number != null && !number.isBlank())
                .map(number -> number.split("\\."))
                .toList();
        int levelCount = Math.max(1, positionSegments.stream().mapToInt(segments -> segments.length).max().orElse(1));
        List<NewLvOzLevelCommand> levels = new ArrayList<>();
        for (int level = 0; level < levelCount; level++) {
            int currentLevel = level;
            int digits = Math.max(1, positionSegments.stream()
                    .filter(segments -> segments.length > currentLevel)
                    .mapToInt(segments -> segments[currentLevel].length())
                    .max()
                    .orElse(1));
            levels.add(new NewLvOzLevelCommand(
                    level + 1,
                    OzFormattingService.defaultLevelLabel(level + 1),
                    digits,
                    1,
                    "0"));
        }

        return levels;
    }

    private void restoreLegacyElementTypes(UUID documentId, List<GaebEditorPositionEntity> positions) {
        if (positions.stream().noneMatch(position -> !position.hasKnownElementType())) {
            return;
        }
        GaebDocumentEntity document = requireDocument(documentId);
        Map<String, Boolean> hierarchyTypes = new LinkedHashMap<>();
        GaebProject originalProject = gaebXmlParser.parse(
                new java.io.ByteArrayInputStream(document.getOriginalContent()));
        for (int boqIndex = 0; boqIndex < originalProject.getBoqs().size(); boqIndex++) {
            for (GaebPosition original : originalProject.getBoqs().get(boqIndex).getPositions()) {
                if (original.getOriginalNumber() != null) {
                    hierarchyTypes.putIfAbsent(
                            boqIndex + ":" + original.getOriginalNumber(), original.isHierarchyStage());
                }
            }
        }
        for (GaebEditorPositionEntity position : positions) {
            if (!position.hasKnownElementType()) {
                position.setHierarchyStage(hierarchyTypes.getOrDefault(
                        position.getBoqIndex() + ":" + position.getOriginalPositionNumber(), false));
            }
        }
    }

    private String normalizeOrDefault(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim();
    }

    private String normalizeParentOz(String parentOz) {
        if (parentOz == null) {
            return null;
        }
        String normalized = parentOz.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private boolean matchesParentAndLevel(String oz, String parentOz, int level) {
        String[] parts = oz.split("\\.");
        if (parts.length != level) {
            return false;
        }
        if (parentOz == null) {
            return level == 1;
        }
        String[] parentParts = parentOz.split("\\.");
        if (parentParts.length != level - 1) {
            return false;
        }
        for (int i = 0; i < parentParts.length; i++) {
            if (!parts[i].equals(parentParts[i])) {
                return false;
            }
        }
        return true;
    }

    private String getSegmentAtLevel(String oz, int level) {
        String[] parts = oz.split("\\.");
        return parts[level - 1];
    }

    private int parseNumericSegment(String segment) {
        String digitsOnly = segment.replaceAll("\\D", "");
        if (digitsOnly.isEmpty()) {
            return -1;
        }
        try {
            return Integer.parseInt(digitsOnly);
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private static String sha256Hex(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

}

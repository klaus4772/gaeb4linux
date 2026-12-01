package com.example.gaebviewer.application.editor;

import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorSettingOptionEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorSettingOptionRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorSettingsEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorSettingsRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebAllowedUnitEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebAllowedUnitRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalServiceEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalServiceRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalBoqEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalBoqRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionRepository;
import com.example.gaebviewer.infrastructure.gaeb.GaebXmlParser;
import com.example.gaebviewer.domain.GaebPosition;
import com.example.gaebviewer.infrastructure.editor.persistence.SettingOptionKey;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.io.InputStream;
import java.math.BigDecimal;

@Service
@Transactional
public class GaebEditorSettingsService {

    private final GaebEditorSettingsRepository settingsRepository;
    private final GaebEditorSettingOptionRepository optionRepository;
    private final GaebAllowedUnitRepository allowedUnitRepository;
    private final GaebInternalServiceRepository internalServiceRepository;
    private final GaebInternalBoqRepository internalBoqRepository;
    private final GaebXmlParser gaebXmlParser;
    private final GaebEditorPositionRepository positionRepository;

    public GaebEditorSettingsService(GaebEditorSettingsRepository settingsRepository,
                                     GaebEditorSettingOptionRepository optionRepository,
                                     GaebAllowedUnitRepository allowedUnitRepository,
                                     GaebInternalServiceRepository internalServiceRepository,
                                     GaebInternalBoqRepository internalBoqRepository,
                                     GaebXmlParser gaebXmlParser,
                                     GaebEditorPositionRepository positionRepository) {
        this.settingsRepository = settingsRepository;
        this.optionRepository = optionRepository;
        this.allowedUnitRepository = allowedUnitRepository;
        this.internalServiceRepository = internalServiceRepository;
        this.internalBoqRepository = internalBoqRepository;
        this.gaebXmlParser = gaebXmlParser;
        this.positionRepository = positionRepository;
    }

    @Transactional(readOnly = true)
    public GaebEditorSettingsEntity loadSettings() {
        return settingsRepository.findById(GaebEditorSettingsEntity.SINGLETON_ID)
                .orElse(new GaebEditorSettingsEntity(GaebEditorSettingsEntity.SINGLETON_ID, "P", 5));
    }

    public GaebEditorSettingsEntity saveProjectNumberSettings(String prefix, int digits) {
        String normalizedPrefix = prefix == null ? "" : prefix.trim();
        if (digits < 1) {
            throw new IllegalArgumentException("projectNumberDigits must be >= 1");
        }
        GaebEditorSettingsEntity settings = settingsRepository.findById(GaebEditorSettingsEntity.SINGLETON_ID)
                .orElse(new GaebEditorSettingsEntity(GaebEditorSettingsEntity.SINGLETON_ID, "P", 5));
        settings.setProjectNumberPrefix(normalizedPrefix);
        settings.setProjectNumberDigits(digits);
        return settingsRepository.save(settings);
    }

    @Transactional(readOnly = true)
    public List<GaebEditorSettingOptionEntity> loadOptions(SettingOptionKey key) {
        return optionRepository.findByOptionKeyOrderBySortOrderAsc(key);
    }

    public GaebEditorSettingOptionEntity addOption(SettingOptionKey key, String value) {
        String normalized = normalizeValue(value);
        if (optionRepository.existsByOptionKeyAndOptionValue(key, normalized)) {
            throw new IllegalArgumentException("Option already exists: " + normalized);
        }
        int sortOrder = optionRepository.findMaxSortOrderByOptionKey(key).orElse(-1) + 1;
        return optionRepository.save(new GaebEditorSettingOptionEntity(UUID.randomUUID(), key, normalized, sortOrder));
    }

    @Transactional(readOnly = true)
    public List<GaebAllowedUnitEntity> loadAllowedUnits() {
        return allowedUnitRepository.findAllByOrderByUnitAsc();
    }

    public GaebAllowedUnitEntity addAllowedUnit(String unit, int dimension) {
        String normalized = normalizeUnit(unit);
        validateDimension(dimension);
        if (allowedUnitRepository.findAll().stream()
                .anyMatch(existing -> normalizeUnitForComparison(existing.getUnit())
                        .equals(normalizeUnitForComparison(normalized)))) {
            throw new IllegalArgumentException("Unit already exists or is equivalent: " + normalized);
        }
        return allowedUnitRepository.save(new GaebAllowedUnitEntity(UUID.randomUUID(), normalized, dimension));
    }

    public GaebAllowedUnitEntity updateAllowedUnit(UUID unitId, String unit, int dimension) {
        GaebAllowedUnitEntity existing = allowedUnitRepository.findById(unitId)
                .orElseThrow(() -> new EntityNotFoundException("No allowed unit found for id " + unitId));
        String normalized = normalizeUnit(unit);
        validateDimension(dimension);
        boolean duplicate = allowedUnitRepository.findAll().stream()
                .filter(candidate -> !candidate.getId().equals(unitId))
                .anyMatch(candidate -> normalizeUnitForComparison(candidate.getUnit())
                        .equals(normalizeUnitForComparison(normalized)));
        if (duplicate) {
            throw new IllegalArgumentException("Unit already exists or is equivalent: " + normalized);
        }
        existing.setUnit(normalized);
        existing.setDimension(dimension);
        return existing;
    }

    public void deleteAllowedUnit(UUID unitId) {
        if (!allowedUnitRepository.existsById(unitId)) {
            throw new EntityNotFoundException("No allowed unit found for id " + unitId);
        }
        allowedUnitRepository.deleteById(unitId);
    }

    public List<GaebInternalServiceEntity> loadInternalServices() {
        migrateLegacyServices();
        return internalBoqRepository.findFirstByMasterTrue()
                .map(boq -> internalServiceRepository.findByBoqIdOrderByServiceNumberAsc(boq.getId()))
                .orElseGet(List::of);
    }

    public GaebInternalServiceEntity addInternalService(String serviceNumber, String shortText, String longText) {
        migrateLegacyServices();
        GaebInternalBoqEntity boq = internalBoqRepository.findFirstByMasterTrue()
                .orElseGet(() -> internalBoqRepository.save(
                        new GaebInternalBoqEntity(UUID.randomUUID(), "Interne Leistungen", true)));
        return addInternalService(boq.getId(), serviceNumber, shortText, longText, null, null, null);
    }

    public List<GaebInternalBoqEntity> loadInternalBoqs() {
        migrateLegacyServices();
        return internalBoqRepository.findAllByOrderByNameAsc();
    }

    public GaebInternalBoqEntity addInternalBoq(String name) {
        migrateLegacyServices();
        return internalBoqRepository.save(new GaebInternalBoqEntity(UUID.randomUUID(),
                normalizeRequiredValue(name, "LV-Bezeichnung", 255), false));
    }

    public void renameInternalBoq(UUID id, String name) {
        requireInternalBoq(id).setName(normalizeRequiredValue(name, "LV-Bezeichnung", 255));
    }

    public void setMasterInternalBoq(UUID id) {
        GaebInternalBoqEntity target = requireInternalBoq(id);
        internalBoqRepository.findAll().forEach(boq -> boq.setMaster(boq.getId().equals(target.getId())));
    }

    public void deleteInternalBoq(UUID id) {
        GaebInternalBoqEntity boq = requireInternalBoq(id);
        internalServiceRepository.deleteAll(internalServiceRepository.findByBoqIdOrderByServiceNumberAsc(id));
        internalBoqRepository.delete(boq);
    }

    public List<GaebInternalServiceEntity> loadInternalServices(UUID boqId) {
        requireInternalBoq(boqId);
        return internalServiceRepository.findByBoqIdOrderByServiceNumberAsc(boqId);
    }

    public GaebInternalServiceEntity findInternalServiceByNumber(String number) {
        if (number == null) return null;
        return internalServiceRepository.findByServiceNumber(number).orElse(null);
    }

    public GaebInternalServiceEntity findInternalService(UUID id) {
        return id == null ? null : internalServiceRepository.findById(id).orElse(null);
    }

    public GaebInternalServiceEntity addInternalService(UUID boqId, String serviceNumber, String shortText,
                                                        String longText, String unit, BigDecimal quantity, BigDecimal price) {
        requireInternalBoq(boqId);
        if (serviceNumber == null || serviceNumber.isBlank()) {
            serviceNumber = nextServiceNumber();
        }
        String normalizedNumber = normalizeRequiredValue(serviceNumber, "Internal service number", 50);
        String normalizedShortText = normalizeOptionalText(shortText, "Kurztext", 100000);
        String normalizedLongText = normalizeOptionalText(longText, "Langtext", 100000);
        validateInternalValues(unit, quantity, price);
        if (internalServiceRepository.existsByServiceNumber(normalizedNumber)) {
            throw new IllegalArgumentException("Internal service number already exists: " + normalizedNumber);
        }
        GaebInternalServiceEntity entity = new GaebInternalServiceEntity(
                UUID.randomUUID(), normalizedNumber, normalizedShortText, normalizedLongText);
        entity.setBoqId(boqId);
        entity.setUnit(unit == null ? null : unit.trim());
        entity.setQuantity(quantity);
        entity.setUnitPrice(price);
        return internalServiceRepository.save(entity);
    }

    public GaebInternalServiceEntity updateInternalService(
            UUID serviceId, String serviceNumber, String shortText, String longText) {
        GaebInternalServiceEntity existing = internalServiceRepository.findById(serviceId)
                .orElseThrow(() -> new EntityNotFoundException("No internal service found for id " + serviceId));
        return updateInternalService(serviceId, serviceNumber, shortText, longText,
                existing.getUnit(), existing.getQuantity(), existing.getUnitPrice());
    }

    public GaebInternalServiceEntity updateInternalService(UUID serviceId, String serviceNumber, String shortText,
                                                            String longText, String unit, BigDecimal quantity, BigDecimal price) {
        GaebInternalServiceEntity existing = internalServiceRepository.findById(serviceId)
                .orElseThrow(() -> new EntityNotFoundException("No internal service found for id " + serviceId));
        String normalizedNumber = normalizeRequiredValue(serviceNumber, "Internal service number", 50);
        String normalizedShortText = normalizeOptionalText(shortText, "Kurztext", 100000);
        String normalizedLongText = normalizeOptionalText(longText, "Langtext", 100000);
        validateInternalValues(unit, quantity, price);
        if (!existing.getServiceNumber().equals(normalizedNumber)
                && internalServiceRepository.existsByServiceNumber(normalizedNumber)) {
            throw new IllegalArgumentException("Internal service number already exists: " + normalizedNumber);
        }
        existing.setServiceNumber(normalizedNumber);
        existing.setShortText(normalizedShortText);
        existing.setLongText(normalizedLongText);
        existing.setUnit(unit == null ? null : unit.trim());
        existing.setQuantity(quantity);
        existing.setUnitPrice(price);
        return existing;
    }

    public int importInternalBoqItems(UUID boqId, InputStream input) {
        requireInternalBoq(boqId);
        List<GaebPosition> positions = gaebXmlParser.parseItems(input).getBoqs().stream()
                .flatMap(boq -> boq.getPositions().stream()).toList();
        if (positions.isEmpty()) {
            throw new IllegalArgumentException("Die GAEB-Datei enthält keine Positionen (Item).");
        }
        var usedNumbers = new java.util.HashSet<>(internalServiceRepository.findAllByOrderByServiceNumberAsc().stream()
                .map(GaebInternalServiceEntity::getServiceNumber).toList());
        long next = 1;
        for (GaebPosition position : positions) {
            while (usedNumbers.contains(Long.toString(next))) next++;
            String number = Long.toString(next++);
            usedNumbers.add(number);
            addInternalService(boqId, number, position.getShortText(), position.getLongText(),
                    position.getUnit(), position.getQuantity(), position.getUnitPrice());
        }
        return positions.size();
    }

    private void migrateLegacyServices() {
        List<GaebInternalServiceEntity> legacy = internalServiceRepository.findByBoqIdIsNull();
        if (legacy.isEmpty()) return;
        GaebInternalBoqEntity boq = internalBoqRepository.findFirstByMasterTrue()
                .orElseGet(() -> internalBoqRepository.save(
                        new GaebInternalBoqEntity(UUID.randomUUID(), "Bisherige interne Leistungen", true)));
        legacy.forEach(service -> service.setBoqId(boq.getId()));
        for (var position : positionRepository.findAll()) {
            if (position.getInternalServiceId() == null && position.getInternalServiceNumber() != null) {
                legacy.stream().filter(service -> service.getServiceNumber().equals(position.getInternalServiceNumber()))
                        .findFirst().ifPresent(service -> position.setInternalServiceId(service.getId()));
            }
        }
    }

    private GaebInternalBoqEntity requireInternalBoq(UUID id) {
        return internalBoqRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Internes LV nicht gefunden: " + id));
    }

    private String nextServiceNumber() {
        long value = 1;
        while (internalServiceRepository.existsByServiceNumber(Long.toString(value))) value++;
        return Long.toString(value);
    }

    private String normalizeOptionalText(String value, String field, int maxLength) {
        String result = value == null ? "" : value;
        if (result.length() > maxLength) throw new IllegalArgumentException(field + " ist zu lang.");
        return result;
    }

    private void validateInternalValues(String unit, BigDecimal quantity, BigDecimal price) {
        if (unit != null && unit.trim().length() > 20) throw new IllegalArgumentException("Die Einheit ist zu lang.");
        for (BigDecimal number : new BigDecimal[] {quantity, price}) {
            if (number != null) {
                BigDecimal normalized = number.stripTrailingZeros();
                if (number.signum() < 0 || normalized.scale() > 4
                        || normalized.precision() - normalized.scale() > 14) {
                    throw new IllegalArgumentException("Menge und EP müssen nichtnegative Zahlen mit höchstens 14 Vor- und 4 Nachkommastellen sein.");
                }
            }
        }
    }

    public void deleteInternalService(UUID serviceId) {
        if (!internalServiceRepository.existsById(serviceId)) {
            throw new EntityNotFoundException("No internal service found for id " + serviceId);
        }
        internalServiceRepository.deleteById(serviceId);
    }

    public static String normalizeUnitForComparison(String unit) {
        if (unit == null) {
            return "";
        }
        String normalized = unit.trim()
                .toLowerCase(java.util.Locale.ROOT)
                .replace('²', '2')
                .replace('³', '3')
                .replaceAll("\\s+", "");
        return switch (normalized) {
            case "st", "stk", "stck" -> "st";
            default -> normalized;
        };
    }

    @Transactional(readOnly = true)
    public boolean isAllowedOptionValue(SettingOptionKey key, String value) {
        if (value == null || value.trim().isEmpty()) {
            return true;
        }
        var options = optionRepository.findByOptionKeyOrderBySortOrderAsc(key);
        if (options.isEmpty()) {
            return true;
        }
        return optionRepository.existsByOptionKeyAndOptionValue(key, value.trim());
    }

    public GaebEditorSettingOptionEntity updateOption(UUID optionId, String newValue) {
        GaebEditorSettingOptionEntity option = optionRepository.findById(optionId)
                .orElseThrow(() -> new EntityNotFoundException("No option found for id " + optionId));
        String normalized = normalizeValue(newValue);
        if (!option.getOptionValue().equals(normalized)
                && optionRepository.existsByOptionKeyAndOptionValue(option.getOptionKey(), normalized)) {
            throw new IllegalArgumentException("Option already exists: " + normalized);
        }
        option.setOptionValue(normalized);
        return option;
    }

    public void deleteOption(UUID optionId) {
        GaebEditorSettingOptionEntity option = optionRepository.findById(optionId)
                .orElseThrow(() -> new EntityNotFoundException("No option found for id " + optionId));
        SettingOptionKey key = option.getOptionKey();
        optionRepository.delete(option);
        normalizeSortOrder(key);
    }

    public void moveOptionUp(UUID optionId) {
        moveOption(optionId, -1);
    }

    public void moveOptionDown(UUID optionId) {
        moveOption(optionId, 1);
    }

    private void moveOption(UUID optionId, int direction) {
        GaebEditorSettingOptionEntity option = optionRepository.findById(optionId)
                .orElseThrow(() -> new EntityNotFoundException("No option found for id " + optionId));
        List<GaebEditorSettingOptionEntity> options = optionRepository.findByOptionKeyOrderBySortOrderAsc(option.getOptionKey());
        int currentIndex = indexOfOption(options, optionId);
        int targetIndex = currentIndex + direction;
        if (targetIndex < 0 || targetIndex >= options.size()) {
            return;
        }
        GaebEditorSettingOptionEntity target = options.get(targetIndex);
        int currentOrder = option.getSortOrder();
        option.setSortOrder(target.getSortOrder());
        target.setSortOrder(currentOrder);
    }

    private int indexOfOption(List<GaebEditorSettingOptionEntity> options, UUID optionId) {
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).getId().equals(optionId)) {
                return i;
            }
        }
        throw new EntityNotFoundException("No option found for id " + optionId);
    }

    private void normalizeSortOrder(SettingOptionKey key) {
        List<GaebEditorSettingOptionEntity> options = optionRepository.findByOptionKeyOrderBySortOrderAsc(key);
        for (int i = 0; i < options.size(); i++) {
            options.get(i).setSortOrder(i);
        }
    }

    private String normalizeValue(String value) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Option value must not be empty");
        }
        return normalized;
    }

    private String normalizeRequiredValue(String value, String fieldName, int maxLength) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(fieldName + " must not be empty");
        }
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " must not exceed " + maxLength + " characters");
        }
        return normalized;
    }

    private String normalizeUnit(String value) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Unit must not be empty");
        }
        if (normalized.length() > 20) {
            throw new IllegalArgumentException("Unit must not exceed 20 characters");
        }
        return normalized;
    }

    private void validateDimension(int dimension) {
        if (dimension < 0 || dimension > 3) {
            throw new IllegalArgumentException("Dimension must be between 0 and 3");
        }
    }
}

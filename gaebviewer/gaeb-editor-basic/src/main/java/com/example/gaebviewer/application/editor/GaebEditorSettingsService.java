package com.example.gaebviewer.application.editor;

import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorSettingOptionEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorSettingOptionRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorSettingsEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorSettingsRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebAllowedUnitEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebAllowedUnitRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalServiceEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalServiceRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.SettingOptionKey;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class GaebEditorSettingsService {

    private final GaebEditorSettingsRepository settingsRepository;
    private final GaebEditorSettingOptionRepository optionRepository;
    private final GaebAllowedUnitRepository allowedUnitRepository;
    private final GaebInternalServiceRepository internalServiceRepository;

    public GaebEditorSettingsService(GaebEditorSettingsRepository settingsRepository,
                                     GaebEditorSettingOptionRepository optionRepository,
                                     GaebAllowedUnitRepository allowedUnitRepository,
                                     GaebInternalServiceRepository internalServiceRepository) {
        this.settingsRepository = settingsRepository;
        this.optionRepository = optionRepository;
        this.allowedUnitRepository = allowedUnitRepository;
        this.internalServiceRepository = internalServiceRepository;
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

    @Transactional(readOnly = true)
    public List<GaebInternalServiceEntity> loadInternalServices() {
        return internalServiceRepository.findAllByOrderByServiceNumberAsc();
    }

    public GaebInternalServiceEntity addInternalService(String serviceNumber, String shortText, String longText) {
        String normalizedNumber = normalizeRequiredValue(serviceNumber, "Internal service number", 50);
        String normalizedShortText = normalizeRequiredValue(shortText, "Internal service short text", 255);
        String normalizedLongText = normalizeRequiredValue(longText, "Internal service long text", 4000);
        if (internalServiceRepository.existsByServiceNumber(normalizedNumber)) {
            throw new IllegalArgumentException("Internal service number already exists: " + normalizedNumber);
        }
        return internalServiceRepository.save(new GaebInternalServiceEntity(
                UUID.randomUUID(), normalizedNumber, normalizedShortText, normalizedLongText));
    }

    public GaebInternalServiceEntity updateInternalService(
            UUID serviceId, String serviceNumber, String shortText, String longText) {
        GaebInternalServiceEntity existing = internalServiceRepository.findById(serviceId)
                .orElseThrow(() -> new EntityNotFoundException("No internal service found for id " + serviceId));
        String normalizedNumber = normalizeRequiredValue(serviceNumber, "Internal service number", 50);
        String normalizedShortText = normalizeRequiredValue(shortText, "Internal service short text", 255);
        String normalizedLongText = normalizeRequiredValue(longText, "Internal service long text", 4000);
        if (!existing.getServiceNumber().equals(normalizedNumber)
                && internalServiceRepository.existsByServiceNumber(normalizedNumber)) {
            throw new IllegalArgumentException("Internal service number already exists: " + normalizedNumber);
        }
        existing.setServiceNumber(normalizedNumber);
        existing.setShortText(normalizedShortText);
        existing.setLongText(normalizedLongText);
        return existing;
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

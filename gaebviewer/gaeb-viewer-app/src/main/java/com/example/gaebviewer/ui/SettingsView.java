package com.example.gaebviewer.ui;

import com.example.gaebviewer.application.editor.GaebEditorSettingsService;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorSettingOptionEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorSettingsEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebAllowedUnitEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalServiceEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.SettingOptionKey;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.Route;

import java.util.List;

@Route("settings")
public class SettingsView extends VerticalLayout {

    private final GaebEditorSettingsService settingsService;

    private final TextField prefixField = new TextField("projectNumberPrefix");
    private final IntegerField digitsField = new IntegerField("projectNumberDigits");
    private final Select<SettingOptionKey> optionKeySelect = new Select<>();
    private final Grid<GaebEditorSettingOptionEntity> optionGrid = new Grid<>();
    private final TextField optionValueField = new TextField("Wert");
    private final Grid<GaebAllowedUnitEntity> unitGrid = new Grid<>();
    private final TextField unitValueField = new TextField("Zugelassene Einheit");
    private final Select<Integer> unitDimensionSelect = new Select<>();
    private final Grid<GaebInternalServiceEntity> internalServiceGrid = new Grid<>();
    private final TextField serviceNumberField = new TextField("Interne Leistungsnummer");
    private final TextField serviceShortTextField = new TextField("Kurztext");
    private final TextArea serviceLongTextField = new TextArea("Langtext");

    private GaebEditorSettingOptionEntity selectedOption;
    private GaebAllowedUnitEntity selectedUnit;
    private GaebInternalServiceEntity selectedInternalService;

    public SettingsView(GaebEditorSettingsService settingsService) {
        this.settingsService = settingsService;

        setSizeFull();
        add(new H2("Einstellungen"));

        digitsField.setMin(1);
        Button saveProjectNumber = new Button("Projektnummer speichern", e -> saveProjectNumberSettings());
        saveProjectNumber.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        add(new HorizontalLayout(prefixField, digitsField, saveProjectNumber));

        optionKeySelect.setLabel("Option-Feld");
        optionKeySelect.setItems(SettingOptionKey.values());
        optionKeySelect.setValue(SettingOptionKey.NAME);
        optionKeySelect.addValueChangeListener(e -> reloadOptions());

        optionGrid.addColumn(GaebEditorSettingOptionEntity::getOptionValue).setHeader("Wert");
        optionGrid.setHeight("320px");
        optionGrid.addSelectionListener(e -> {
            selectedOption = e.getFirstSelectedItem().orElse(null);
            optionValueField.setValue(selectedOption == null ? "" : selectedOption.getOptionValue());
        });

        Button addButton = new Button("Hinzufügen", e -> addOption());
        Button update = new Button("Bearbeiten", e -> updateOption());
        Button delete = new Button("Löschen", e -> deleteOption());
        Button up = new Button("Nach oben", e -> moveUp());
        Button down = new Button("Nach unten", e -> moveDown());

        add(optionKeySelect, optionGrid, optionValueField, new HorizontalLayout(addButton, update, delete, up, down));

        unitDimensionSelect.setLabel("Dimension");
        unitDimensionSelect.setItems(0, 1, 2, 3);
        unitDimensionSelect.setValue(0);
        unitGrid.addColumn(GaebAllowedUnitEntity::getUnit).setHeader("Einheit");
        unitGrid.addColumn(GaebAllowedUnitEntity::getDimension).setHeader("Dimension");
        unitGrid.setHeight("320px");
        unitGrid.addSelectionListener(event -> {
            selectedUnit = event.getFirstSelectedItem().orElse(null);
            unitValueField.setValue(selectedUnit == null ? "" : selectedUnit.getUnit());
            unitDimensionSelect.setValue(selectedUnit == null ? 0 : selectedUnit.getDimension());
        });
        Button addUnit = new Button("Einheit hinzufügen", event -> addUnit());
        Button updateUnit = new Button("Einheit bearbeiten", event -> updateUnit());
        Button deleteUnit = new Button("Einheit löschen", event -> deleteUnit());
        add(new H2("Zugelassene Einheiten"), unitGrid, new HorizontalLayout(unitValueField, unitDimensionSelect),
                new HorizontalLayout(addUnit, updateUnit, deleteUnit));
        internalServiceGrid.addColumn(GaebInternalServiceEntity::getServiceNumber).setHeader("Leistungsnummer");
        internalServiceGrid.addColumn(GaebInternalServiceEntity::getShortText).setHeader("Kurztext");
        internalServiceGrid.addColumn(GaebInternalServiceEntity::getLongText).setHeader("Langtext");
        internalServiceGrid.setHeight("320px");
        internalServiceGrid.addSelectionListener(event -> {
            selectedInternalService = event.getFirstSelectedItem().orElse(null);
            serviceNumberField.setValue(selectedInternalService == null ? "" : selectedInternalService.getServiceNumber());
            serviceShortTextField.setValue(selectedInternalService == null ? "" : selectedInternalService.getShortText());
            serviceLongTextField.setValue(selectedInternalService == null ? "" : selectedInternalService.getLongText());
        });
        serviceLongTextField.setWidthFull();
        serviceLongTextField.setHeight("120px");
        Button addService = new Button("Leistung hinzufügen", event -> addInternalService());
        Button updateService = new Button("Leistung bearbeiten", event -> updateInternalService());
        Button deleteService = new Button("Leistung löschen", event -> deleteInternalService());
        add(new H2("Interne Leistungen"), internalServiceGrid,
                new HorizontalLayout(serviceNumberField, serviceShortTextField),
                serviceLongTextField, new HorizontalLayout(addService, updateService, deleteService));
        loadSettings();
        reloadOptions();
        reloadUnits();
        reloadInternalServices();
    }

    private void loadSettings() {
        GaebEditorSettingsEntity settings = settingsService.loadSettings();
        prefixField.setValue(settings.getProjectNumberPrefix());
        digitsField.setValue(settings.getProjectNumberDigits());
    }

    private void saveProjectNumberSettings() {
        try {
            settingsService.saveProjectNumberSettings(prefixField.getValue(), digitsField.getValue() == null ? 0 : digitsField.getValue());
            Notification.show("Einstellungen gespeichert.");
        } catch (Exception ex) {
            Notification.show("Fehler: " + ex.getMessage());
        }
    }

    private void reloadOptions() {
        List<GaebEditorSettingOptionEntity> options = settingsService.loadOptions(optionKeySelect.getValue());
        optionGrid.setItems(options);
        selectedOption = null;
        optionValueField.clear();
    }

    private void addOption() {
        try {
            settingsService.addOption(optionKeySelect.getValue(), optionValueField.getValue());
            reloadOptions();
        } catch (Exception ex) {
            Notification.show("Fehler: " + ex.getMessage());
        }
    }

    private void updateOption() {
        if (selectedOption == null) {
            return;
        }
        try {
            settingsService.updateOption(selectedOption.getId(), optionValueField.getValue());
            reloadOptions();
        } catch (Exception ex) {
            Notification.show("Fehler: " + ex.getMessage());
        }
    }

    private void deleteOption() {
        if (selectedOption == null) {
            return;
        }
        settingsService.deleteOption(selectedOption.getId());
        reloadOptions();
    }

    private void moveUp() {
        if (selectedOption == null) {
            return;
        }
        settingsService.moveOptionUp(selectedOption.getId());
        reloadOptions();
    }

    private void moveDown() {
        if (selectedOption == null) {
            return;
        }
        settingsService.moveOptionDown(selectedOption.getId());
        reloadOptions();
    }

    private void reloadUnits() {
        unitGrid.setItems(settingsService.loadAllowedUnits());
        selectedUnit = null;
        unitValueField.clear();
        unitDimensionSelect.setValue(0);
    }

    private void addUnit() {
        try {
            settingsService.addAllowedUnit(unitValueField.getValue(),
                    unitDimensionSelect.getValue() == null ? -1 : unitDimensionSelect.getValue());
            reloadUnits();
        } catch (Exception ex) {
            Notification.show("Fehler: " + ex.getMessage());
        }
    }

    private void updateUnit() {
        if (selectedUnit == null) {
            return;
        }
        try {
            settingsService.updateAllowedUnit(selectedUnit.getId(), unitValueField.getValue(),
                    unitDimensionSelect.getValue() == null ? -1 : unitDimensionSelect.getValue());
            reloadUnits();
        } catch (Exception ex) {
            Notification.show("Fehler: " + ex.getMessage());
        }
    }

    private void deleteUnit() {
        if (selectedUnit == null) {
            return;
        }
        try {
            settingsService.deleteAllowedUnit(selectedUnit.getId());
            reloadUnits();
        } catch (Exception ex) {
            Notification.show("Fehler: " + ex.getMessage());
        }
    }

    private void reloadInternalServices() {
        internalServiceGrid.setItems(settingsService.loadInternalServices());
        selectedInternalService = null;
        serviceNumberField.clear();
        serviceShortTextField.clear();
        serviceLongTextField.clear();
    }

    private void addInternalService() {
        try {
            settingsService.addInternalService(serviceNumberField.getValue(),
                    serviceShortTextField.getValue(), serviceLongTextField.getValue());
            reloadInternalServices();
        } catch (Exception ex) {
            Notification.show("Fehler: " + ex.getMessage());
        }
    }

    private void updateInternalService() {
        if (selectedInternalService == null) {
            return;
        }
        try {
            settingsService.updateInternalService(selectedInternalService.getId(), serviceNumberField.getValue(),
                    serviceShortTextField.getValue(), serviceLongTextField.getValue());
            reloadInternalServices();
        } catch (Exception ex) {
            Notification.show("Fehler: " + ex.getMessage());
        }
    }

    private void deleteInternalService() {
        if (selectedInternalService == null) {
            return;
        }
        try {
            settingsService.deleteInternalService(selectedInternalService.getId());
            reloadInternalServices();
        } catch (Exception ex) {
            Notification.show("Fehler: " + ex.getMessage());
        }
    }
}

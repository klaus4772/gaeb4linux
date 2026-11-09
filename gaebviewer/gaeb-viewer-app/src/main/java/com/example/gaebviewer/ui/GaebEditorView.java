package com.example.gaebviewer.ui;

import com.example.gaebviewer.application.editor.EditorApplicationService;
import com.example.gaebviewer.application.editor.HierarchyStageCreateCommand;
import com.example.gaebviewer.application.editor.GaebEditorSettingsService;
import com.example.gaebviewer.application.editor.GaebMasterDataService;
import com.example.gaebviewer.application.editor.GaebEditorSettingsService;
import com.example.gaebviewer.application.editor.NamedMasterData;
import com.example.gaebviewer.application.editor.NewLvCreationCommand;
import com.example.gaebviewer.application.editor.NewLvOzLevelCommand;
import com.example.gaebviewer.application.editor.PositionCreateCommand;
import com.example.gaebviewer.application.editor.PositionUpdateCommand;
import com.example.gaebviewer.application.editor.ProjectNumberService;
import com.example.gaebviewer.application.gaeb.GaebExportFormat;
import com.example.gaebviewer.application.gaeb.GaebExportService;
import com.example.gaebviewer.application.gaeb.GaebFormatConverter;
import com.example.gaebviewer.application.gaeb.GaebInfoTagReader;
import com.example.gaebviewer.application.gaeb.GaebPdfExportService;
import com.example.gaebviewer.application.gaeb.GaebSchemaVersion;
import com.example.gaebviewer.application.gaeb.PriceNumberParser;
import com.example.gaebviewer.domain.GaebPosition;
import com.example.gaebviewer.domain.GaebPriceCalculator;
import com.example.gaebviewer.domain.GaebTextComplement;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebAllowedUnitEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalServiceEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebDocumentOzLevelEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorTextComplementEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.SettingOptionKey;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.component.upload.receivers.MemoryBuffer;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.StreamResource;
import com.vaadin.flow.theme.lumo.LumoUtility;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Route("editor")
public class GaebEditorView extends VerticalLayout implements BeforeEnterObserver {

    private final EditorApplicationService editorApplicationService;
    private final GaebEditorSettingsService settingsService;
    private final GaebMasterDataService masterDataService;
    private final ProjectNumberService projectNumberService;
    private final GaebExportService gaebExportService;
    private final GaebFormatConverter gaebFormatConverter;
    private final GaebPdfExportService gaebPdfExportService;

    private final TreeGrid<GaebEditorPositionEntity> positionGrid = new TreeGrid<>();
    private final java.util.Set<String> expandedPositionNumbers = new java.util.HashSet<>();
    private UUID expandedDocumentId;
    private final TextField ordnungszahlField = new TextField("Ordnungszahl");
    private final TextField quantityField = new TextField("Menge");
    private final TextField unitField = new TextField("Einheit");
    private final TextField unitPriceField = new TextField("Einheitspreis");
    private final TextField calculatedPriceField = new TextField("Kalkulationspreis");
    private final TextField positionTotalPriceField = new TextField("Gesamtpreis");
    private final Span positionTotalPriceCurrency = new Span("€");
    private final TextField lvTotalPriceField = new TextField("Gesamtpreis LV");
    private final Span calculatedPriceCurrency = new Span("€");
    private final Span lvTotalPriceCurrency = new Span("€");
    private final TextArea shortTextField = new TextArea("Kurztext");
    private final TextArea longTextField = new TextArea("Langtext");
    private final Select<GaebAllowedUnitEntity> internalUnitSelect = new Select<>();
    private final Div internalUnitContainer = new Div();
    private final Select<GaebInternalServiceEntity> internalServiceSelect = new Select<>();
    private final Div internalServiceContainer = new Div();
    private final HorizontalLayout numbersRow = new HorizontalLayout();
    private final HorizontalLayout internalMappingsRow = new HorizontalLayout();
    private final TextArea textAdditionField = new TextArea("Textergänzung");
    private final Button saveButton = new Button("Änderungen speichern");
    private final Button addButton = new Button("Position hinzufügen");
    private final Button addStageButton = new Button("Stufe anlegen");
    private final Button deleteButton = new Button("Position löschen");
    private final Button copyButton = new Button("Position kopieren");
    private final Button moveUpButton = new Button("↑ Nach oben");
    private final Button moveDownButton = new Button("↓ Nach unten");
    private final Anchor originalDownloadAnchor = new Anchor();
    private final Button originalDownloadButton = new Button("Original-Datei herunterladen");
    private final Select<GaebExportFormat> formatSelect = new Select<>();
    private final Button exportButton = new Button("Speichern");
    private final Anchor exportAnchor = new Anchor();
    private final Checkbox editableCheckbox = new Checkbox("LV änderbar", true);
    private final Button newLvButton = new Button("Neues LV erstellen");
    private final Button editMetadataButton = new Button("LV-Informationen bearbeiten");
    private final Span positionCountInfo = new Span();
    private String currentCurrencySymbol = "€";
    private String currentSavedInternalUnit;
    private String currentSavedInternalServiceNumber;

    private UUID currentDocumentId;
    private GaebEditorPositionEntity currentPosition;
    private String currentFileName;
    private boolean currentDocumentEditable = true;
    private boolean suppressEditableChangeEvent = false;

    public GaebEditorView(EditorApplicationService editorApplicationService,
                          GaebEditorSettingsService settingsService,
                          GaebMasterDataService masterDataService,
                          ProjectNumberService projectNumberService,
                          GaebExportService gaebExportService,
                          GaebFormatConverter gaebFormatConverter,
                          GaebPdfExportService gaebPdfExportService) {
        this.editorApplicationService = editorApplicationService;
        this.settingsService = settingsService;
        this.masterDataService = masterDataService;
        this.projectNumberService = projectNumberService;
        this.gaebExportService = gaebExportService;
        this.gaebFormatConverter = gaebFormatConverter;
        this.gaebPdfExportService = gaebPdfExportService;

        setSizeFull();
        setPadding(true);
        setSpacing(true);
        addClassNames(LumoUtility.Padding.LARGE, LumoUtility.Gap.MEDIUM);

        H2 title = new H2("GAEB Editor");
        title.addClassNames(LumoUtility.FontSize.XLARGE, LumoUtility.Margin.Bottom.NONE);
        add(title);
        Span hint = buildHint();
        hint.addClassNames(LumoUtility.TextColor.SECONDARY);
        add(hint);

        MemoryBuffer buffer = new MemoryBuffer();
        Upload upload = new Upload(buffer);
        upload.setWidthFull();
        upload.setAcceptedFileTypes(
                ".xml", ".XML",
                ".x80", ".X80", ".x81", ".X81", ".x82", ".X82", ".x83", ".X83",
                ".x84", ".X84", ".x85", ".X85", ".x86", ".X86", ".x87", ".X87"
        );
        upload.setMaxFiles(1);
        upload.addSucceededListener(event -> importFile(buffer, event.getFileName(), upload));

        originalDownloadAnchor.getElement().setAttribute("download", true);
        originalDownloadAnchor.add(originalDownloadButton);
        originalDownloadButton.setEnabled(false);
        originalDownloadButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        formatSelect.setLabel("Zielformat");
        formatSelect.setItems(GaebExportFormat.values());
        formatSelect.setItemLabelGenerator(GaebExportFormat::getLabel);
        formatSelect.setEnabled(false);
        formatSelect.addValueChangeListener(e -> updateExportAvailability());
        exportAnchor.getElement().setAttribute("download", true);
        exportAnchor.add(exportButton);
        exportButton.setEnabled(false);
        exportButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        newLvButton.addClickListener(e -> openNewLvDialog());
        editMetadataButton.addClickListener(e -> openEditMetadataDialog());
        editMetadataButton.setEnabled(false);
        editableCheckbox.addValueChangeListener(e -> onEditableModeToggle(e.getValue()));

        HorizontalLayout toolbar = new HorizontalLayout(
                upload, positionCountInfo, editableCheckbox, newLvButton, editMetadataButton, originalDownloadAnchor,
                formatSelect, exportAnchor);
        toolbar.setWidthFull();
        toolbar.setAlignItems(Alignment.CENTER);
        toolbar.setFlexGrow(1, upload);
        toolbar.addClassNames(LumoUtility.Gap.MEDIUM);

        configureGrid();
        configureDetailPanel();

        HorizontalLayout actionRow = new HorizontalLayout(
                saveButton, addButton, addStageButton, copyButton, moveUpButton, moveDownButton, deleteButton);
        saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        addButton.addThemeVariants(ButtonVariant.LUMO_SUCCESS);
        addStageButton.addThemeVariants(ButtonVariant.LUMO_SUCCESS);
        deleteButton.addThemeVariants(ButtonVariant.LUMO_ERROR);

        configurePriceDisplay(calculatedPriceField);
        configurePriceDisplay(positionTotalPriceField);
        configurePriceDisplay(lvTotalPriceField);
        numbersRow.add(ordnungszahlField, quantityField, unitField, unitPriceField, calculatedPriceField, positionTotalPriceField, lvTotalPriceField);
        numbersRow.setWidthFull();

        internalUnitSelect.setLabel("Zugeordnete Einheit");
        internalUnitSelect.setPlaceholder("Zugelassene Einheit auswählen");
        internalUnitSelect.setEmptySelectionAllowed(true);
        internalUnitSelect.setItemLabelGenerator(unit -> unit == null
                ? ""
                : unit.getUnit() + " (Dimension " + unit.getDimension() + ")");
        internalUnitSelect.setWidthFull();
        internalUnitContainer.setWidth("40%");
        internalUnitContainer.setVisible(false);
        internalUnitContainer.add(internalUnitSelect);
        internalUnitSelect.addValueChangeListener(event -> updateInternalUnitPendingStyle());
        quantityField.addValueChangeListener(event -> updateCalculatedPositionPrice());
        unitPriceField.addValueChangeListener(event -> updateCalculatedPositionPrice());
        internalServiceSelect.setLabel("Zugeordnete Leistung");
        internalServiceSelect.setPlaceholder("Interne Leistung auswählen");
        internalServiceSelect.setEmptySelectionAllowed(true);
        internalServiceSelect.setItemLabelGenerator(service -> service == null
                ? ""
                : service.getServiceNumber() + " - " + service.getShortText());
        internalServiceSelect.setWidthFull();
        internalServiceContainer.setWidth("60%");
        internalServiceContainer.setVisible(false);
        internalServiceContainer.add(internalServiceSelect);
        internalServiceSelect.addValueChangeListener(event -> updateInternalServicePendingStyle());
        internalUnitSelect.addValueChangeListener(event -> {
            GaebAllowedUnitEntity selected = event.getValue();
            if (selected != null && unitField.getValue().isBlank()) {
                unitField.setValue(selected.getUnit());
            }
        });
        internalServiceSelect.addValueChangeListener(event -> {
            GaebInternalServiceEntity selected = event.getValue();
            if (selected != null && shortTextField.getValue().isBlank() && longTextField.getValue().isBlank()) {
                shortTextField.setValue(selected.getShortText());
                longTextField.setValue(selected.getLongText());
            }
        });
        internalMappingsRow.add(internalUnitContainer, internalServiceContainer);
        internalMappingsRow.setWidthFull();
        internalMappingsRow.setAlignItems(Alignment.END);
        internalMappingsRow.setFlexGrow(2, internalUnitContainer);
        internalMappingsRow.setFlexGrow(3, internalServiceContainer);

        VerticalLayout detailLayout = new VerticalLayout(
                numbersRow, shortTextField, longTextField, internalMappingsRow, textAdditionField, actionRow);
        detailLayout.setPadding(false);
        detailLayout.setSpacing(true);
        detailLayout.setSizeFull();
        setDetailEnabled(false);

        HorizontalLayout mainLayout = new HorizontalLayout(positionGrid, detailLayout);
        mainLayout.setSizeFull();
        mainLayout.setFlexGrow(1, positionGrid);
        mainLayout.setFlexGrow(2, detailLayout);

        add(toolbar, mainLayout);
        setFlexGrow(1, mainLayout);
        setUiState("saved");
    }

    private Span buildHint() {
        Span hint = new Span("Import legt ein Projekt mit Projektnummer an. Bei nicht änderbarem LV sind nur "
                + "Einheitspreis und Textergänzung bearbeitbar. Neues LV enthält Assistent für Metadaten und OZ-Struktur.");
        hint.getStyle().set("color", "var(--lumo-secondary-text-color)");
        return hint;
    }

    private void configureGrid() {
        positionGrid.removeAllColumns();
        positionGrid.addHierarchyColumn(GaebEditorPositionEntity::getPositionNumber)
                .setHeader("Ordnungszahl").setWidth("200px").setFlexGrow(0);
        positionGrid.addColumn(p -> nullToEmpty(p.getShortText())).setHeader("Kurztext");
        positionGrid.addColumn(p -> formatNumber(p.getQuantity())).setHeader("Menge").setWidth("110px").setFlexGrow(0);
        positionGrid.addColumn(p -> nullToEmpty(p.getUnit())).setHeader("Einheit").setWidth("90px").setFlexGrow(0);
        positionGrid.addColumn(p -> p.getUnitPrice() == null ? "" : formatPrice(p.getUnitPrice()))
                .setHeader("Einheitspreis").setWidth("130px").setFlexGrow(0);
        positionGrid.setSizeFull();
        positionGrid.addExpandListener(e -> e.getItems().forEach(p -> expandedPositionNumbers.add(p.getPositionNumber())));
        positionGrid.addCollapseListener(e -> e.getItems().forEach(p -> expandedPositionNumbers.remove(p.getPositionNumber())));
        positionGrid.addSelectionListener(event -> showPositionDetails(event.getFirstSelectedItem().orElse(null)));
    }

    private void configureDetailPanel() {
        shortTextField.setWidthFull();
        longTextField.setWidthFull();
        textAdditionField.setWidthFull();
        longTextField.setHeight("180px");
        textAdditionField.setHeight("120px");

        saveButton.addClickListener(e -> saveCurrentPosition());
        deleteButton.addClickListener(e -> deleteCurrentPosition());
        copyButton.addClickListener(e -> openCopyDialog());
        addButton.addClickListener(e -> openAddPositionDialog());
        addStageButton.addClickListener(e -> openAddStageDialog());
        moveUpButton.addClickListener(e -> moveCurrentPosition(-1));
        moveDownButton.addClickListener(e -> moveCurrentPosition(1));
    }

    private void importFile(MemoryBuffer buffer, String fileName, Upload upload) {
        setUiState("loading");
        try {
            byte[] xmlBytes = buffer.getInputStream().readAllBytes();
            GaebDocumentEntity document = editorApplicationService.importProject(
                    xmlBytes, fileName, editableCheckbox.getValue());
            currentDocumentId = document.getId();
            currentFileName = fileName;
            currentDocumentEditable = document.isEditable();

            reloadPositions();
            originalDownloadButton.setEnabled(true);
            updateOriginalDownloadResource();
            setExportFormat(document);

            Notification.show("Projekt " + document.getProjectNumber() + " importiert.");
            setUiState(document.isEditable() ? "editable" : "readOnly");
            upload.getElement().executeJs("this.files = []");
        } catch (Exception e) {
            setUiState("importError");
            Notification.show("Fehler beim Import: " + e.getMessage());
        }
    }

    private void openNewLvDialog() {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Neues LV erstellen");
        dialog.setWidth("1100px");
        dialog.setHeight("85vh");

        TextField prjIdField = new TextField("PrjID");
        prjIdField.setReadOnly(true);
        prjIdField.setValue(projectNumberService.previewNextProjectNumber());
        TextField namePrjField = new TextField("Projektname");
        TextArea lblPrjField = new TextArea("Projektbezeichnung");
        lblPrjField.setHeight("90px");
        TextField boqIdField = new TextField("BoQID");
        boqIdField.setValue("1");

        Select<String> nameSelect = selectWithOptions("Name", loadOptionValues(SettingOptionKey.NAME));
        Select<String> lblBoqSelect = selectWithOptions("LblBoQ", loadOptionValues(SettingOptionKey.LBL_BOQ));
        Select<String> curSelect = selectWithOptions("Währung", loadOptionValues(SettingOptionKey.CUR));
        Select<String> curLblSelect = selectWithOptions("CurLbl", loadOptionValues(SettingOptionKey.CUR_LBL));
        Select<String> cpvCodeSelect = selectWithOptions("CPVCode", loadOptionValues(SettingOptionKey.CPV_CODE));
        
        Select<NamedMasterData> ownerSelect = createMasterDataSelect("Kunde", masterDataService.loadOwners());
        TextField newOwnerField = new TextField("Neuer Auftraggeber");
        Button createOwnerButton = new Button("OWN neu anlegen", e -> {
            NamedMasterData created = masterDataService.createOwner(newOwnerField.getValue());
            ownerSelect.setItems(masterDataService.loadOwners());
            ownerSelect.setValue(created);
            newOwnerField.clear();
        });

        Select<NamedMasterData> siteSelect = createMasterDataSelect("Baustelle", masterDataService.loadConstructionSites());
        TextField newSiteField = new TextField("Neuer Baustellenort");
        Button createSiteButton = new Button("CnstSite neu anlegen", e -> {
            NamedMasterData created = masterDataService.createConstructionSite(newSiteField.getValue());
            siteSelect.setItems(masterDataService.loadConstructionSites());
            siteSelect.setValue(created);
            newSiteField.clear();
        });
        DatePicker bidDateField = new DatePicker("Angebotsdatum");
        DatePicker openDateField = new DatePicker("Eröffnungstermin");
        TimePicker openTimeField = new TimePicker("Eröffnungszeit");
        DatePicker cnstStartField = new DatePicker("Ausführungsbeginn");
        DatePicker cnstEndField = new DatePicker("Ausführungsende");
        DatePicker evalEndField = new DatePicker("Bindefrist");

        TextField submLocField = new TextField("Angebotsabgabe");
        IntegerField hierarchyLevelCountField = new IntegerField("Anzahl Stufen");
        hierarchyLevelCountField.setMin(1);
        hierarchyLevelCountField.setValue(1);

        VerticalLayout ozLevelsLayout = new VerticalLayout();
        ozLevelsLayout.setPadding(false);
        ozLevelsLayout.setSpacing(false);
        List<OzLevelRow> ozRows = new ArrayList<>();
        rebuildOzRows(ozRows, ozLevelsLayout, hierarchyLevelCountField.getValue());
        hierarchyLevelCountField.addValueChangeListener(e -> rebuildOzRows(
                ozRows, ozLevelsLayout, e.getValue() == null ? 1 : e.getValue()));

        FormLayout general = new FormLayout(
                prjIdField, namePrjField, lblPrjField, boqIdField, nameSelect, lblBoqSelect,
                ownerSelect, newOwnerField, createOwnerButton,
                siteSelect, newSiteField, createSiteButton,
                curSelect, curLblSelect, cpvCodeSelect
        );
        general.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 2));

        FormLayout dates = new FormLayout(bidDateField, openDateField, openTimeField, cnstStartField, cnstEndField, evalEndField);
        dates.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 3));

        FormLayout contract = new FormLayout(submLocField);
        contract.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 3));

        VerticalLayout content = new VerticalLayout(
                new H3("Allgemeine Informationen"), general,
                new H3("Termine"), dates,
                new H3("Angebot"), contract,
                new H3("OZ-Struktur"), hierarchyLevelCountField, ozLevelsLayout
        );
        content.setSizeFull();
        content.getStyle().set("overflow", "auto");

        Button create = new Button("LV erstellen", e -> {
            setUiState("saving");
            try {
                List<NewLvOzLevelCommand> ozLevels = new ArrayList<>();
                for (int i = 0; i < ozRows.size(); i++) {
                    OzLevelRow row = ozRows.get(i);
                    ozLevels.add(new NewLvOzLevelCommand(
                            i + 1,
                            row.labelField().getValue(),
                            intValueOrDefault(row.digitsField().getValue(), 4),
                            intValueOrDefault(row.stepField().getValue(), 1),
                            row.fillField().getValue()
                    ));
                }

                NewLvCreationCommand command = new NewLvCreationCommand(
                        namePrjField.getValue(),
                        lblPrjField.getValue(),
                        boqIdField.getValue(),
                        nameSelect.getValue(),
                        lblBoqSelect.getValue(),
                        selectedId(ownerSelect),
                        selectedId(siteSelect),
                        curSelect.getValue(),
                        curLblSelect.getValue(),
                        cpvCodeSelect.getValue(),
                        bidDateField.getValue(),
                        openDateField.getValue(),
                        openTimeField.getValue(),
                        cnstStartField.getValue(),
                        cnstEndField.getValue(),
                        evalEndField.getValue(),
                        submLocField.getValue(),
                        null, null, null, null, null, null,
                        ozLevels
                );

                GaebDocumentEntity document = editorApplicationService.createNewProject(command);
                currentDocumentId = document.getId();
                currentFileName = "new-lv.xml";
                currentDocumentEditable = true;
                suppressEditableChangeEvent = true;
                editableCheckbox.setValue(true);
                suppressEditableChangeEvent = false;
                reloadPositions();
                originalDownloadButton.setEnabled(true);
                updateOriginalDownloadResource();
                setExportFormat(document);
                Notification.show("Neues LV als Projekt " + document.getProjectNumber() + " erstellt.");
                setUiState("editable");
                dialog.close();
            } catch (Exception ex) {
                setUiState("validationError");
                Notification.show("Fehler beim Erstellen: " + ex.getMessage());
            }
        });
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancel = new Button("Abbrechen", e -> dialog.close());
        dialog.add(content);
        dialog.getFooter().add(new HorizontalLayout(create, cancel));
        dialog.open();
    }

    private List<GaebInfoTagReader.InfoEntry> loadInfoEntries(UUID documentId) {
        try {
            byte[] original = editorApplicationService.exportOriginalBytes(documentId);
            return original == null || original.length == 0 ? List.of() : GaebInfoTagReader.read(original);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private void openEditMetadataDialog() {
        if (currentDocumentId == null) {
            return;
        }
        GaebDocumentEntity document = editorApplicationService.loadDocument(currentDocumentId).orElseThrow();
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("LV-Informationen bearbeiten");
        dialog.setWidth("1100px");
        dialog.setHeight("85vh");

        TextField prjIdField = new TextField("PrjID");
        prjIdField.setReadOnly(true);
        prjIdField.setValue(nullToEmpty(document.getPrjId()));
        TextField namePrjField = new TextField("NamePrj");
        namePrjField.setValue(nullToEmpty(document.getNamePrj()));
        TextArea lblPrjField = new TextArea("LblPrj");
        lblPrjField.setHeight("90px");
        lblPrjField.setValue(nullToEmpty(document.getLblPrj()));
        TextField boqIdField = new TextField("BoQID");
        boqIdField.setValue(nullToEmpty(document.getBoqId()));

        Select<String> nameSelect = selectWithExistingOption(
                "Name", loadOptionValues(SettingOptionKey.NAME), document.getNameValue());
        Select<String> lblBoqSelect = selectWithExistingOption(
                "LblBoQ", loadOptionValues(SettingOptionKey.LBL_BOQ), document.getLblBoq());
        Select<String> curSelect = selectWithExistingOption(
                "Cur", loadOptionValues(SettingOptionKey.CUR), document.getCur());
        Select<String> curLblSelect = selectWithExistingOption(
                "CurLbl", loadOptionValues(SettingOptionKey.CUR_LBL), document.getCurLbl());
        Select<String> cpvCodeSelect = selectWithExistingOption(
                "CPVCode", loadOptionValues(SettingOptionKey.CPV_CODE), document.getCpvCode());
        Select<String> catSelect = selectWithExistingOption(
                "Cat", loadOptionValues(SettingOptionKey.CAT), document.getCat());

        Select<NamedMasterData> ownerSelect = createMasterDataSelect("OWN", masterDataService.loadOwners());
        ownerSelect.setValue(findMasterData(masterDataService.loadOwners(), document.getOwnerId()));
        Select<NamedMasterData> siteSelect = createMasterDataSelect("CnstSite", masterDataService.loadConstructionSites());
        siteSelect.setValue(findMasterData(masterDataService.loadConstructionSites(), document.getCnstSiteId()));
        Select<NamedMasterData> requesterSelect = createMasterDataSelect("Requester", masterDataService.loadRequesters());
        requesterSelect.setValue(findMasterData(masterDataService.loadRequesters(), document.getRequesterId()));

        DatePicker bidDateField = new DatePicker("BidDate");
        bidDateField.setValue(document.getBidDate());
        DatePicker openDateField = new DatePicker("OpenDate");
        openDateField.setValue(document.getOpenDate());
        TimePicker openTimeField = new TimePicker("OpenTime");
        openTimeField.setValue(document.getOpenTime());
        DatePicker cnstStartField = new DatePicker("CnstStart");
        cnstStartField.setValue(document.getCnstStart());
        DatePicker cnstEndField = new DatePicker("CnstEnd");
        cnstEndField.setValue(document.getCnstEnd());
        DatePicker evalEndField = new DatePicker("EvalEnd");
        evalEndField.setValue(document.getEvalEnd());

        TextField submLocField = new TextField("SubmLoc");
        submLocField.setValue(nullToEmpty(document.getSubmLoc()));
        TextField warrDurField = new TextField("WarrDur");
        warrDurField.setValue(nullToEmpty(document.getWarrDur()));
        TextField warrUnitField = new TextField("WarrUnit");
        warrUnitField.setValue(nullToEmpty(document.getWarrUnit()));
        TextField contrNoField = new TextField("ContrNo");
        contrNoField.setValue(nullToEmpty(document.getContrNo()));
        DatePicker contrDateField = new DatePicker("ContrDate");
        contrDateField.setValue(document.getContrDate());

        List<GaebDocumentOzLevelEntity> savedLevels =
                editorApplicationService.loadOzLevels(currentDocumentId);
        IntegerField hierarchyLevelCountField = new IntegerField("Anzahl Stufen");
        hierarchyLevelCountField.setMin(1);
        hierarchyLevelCountField.setValue(Math.max(1, document.getHierarchyLevelCount()));
        VerticalLayout ozLevelsLayout = new VerticalLayout();
        ozLevelsLayout.setPadding(false);
        ozLevelsLayout.setSpacing(false);
        List<OzLevelRow> ozRows = new ArrayList<>();
        rebuildOzRows(ozRows, ozLevelsLayout, hierarchyLevelCountField.getValue());
        for (int i = 0; i < Math.min(savedLevels.size(), ozRows.size()); i++) {
            GaebDocumentOzLevelEntity saved = savedLevels.get(i);
            OzLevelRow row = ozRows.get(i);
            row.labelField().setValue(nullToEmpty(saved.getLevelLabel()));
            row.digitsField().setValue(saved.getDigits());
            row.stepField().setValue(saved.getStep());
            row.fillField().setValue(nullToEmpty(saved.getFillCharacter()));
        }
        hierarchyLevelCountField.addValueChangeListener(e -> rebuildOzRows(
                ozRows, ozLevelsLayout, e.getValue() == null ? 1 : e.getValue()));

        FormLayout general = new FormLayout(
                prjIdField, namePrjField, lblPrjField, boqIdField, nameSelect, lblBoqSelect,
                ownerSelect, siteSelect, requesterSelect, curSelect, curLblSelect, cpvCodeSelect
        );
        general.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 2));
        FormLayout dates = new FormLayout(
                bidDateField, openDateField, openTimeField, cnstStartField, cnstEndField, evalEndField);
        dates.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 3));
        FormLayout contract = new FormLayout(
                submLocField, warrDurField, warrUnitField, contrNoField, contrDateField, catSelect);
        contract.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 3));
        VerticalLayout content = new VerticalLayout(
                new H3("Allgemeine Informationen"), general,
                new H3("Termine"), dates,
                new H3("Vergabe / Vertrag"), contract,
                new H3("OZ-Struktur"), hierarchyLevelCountField, ozLevelsLayout
        );
        List<GaebInfoTagReader.InfoEntry> infoEntries = loadInfoEntries(currentDocumentId);
        if (!infoEntries.isEmpty()) {
            Grid<GaebInfoTagReader.InfoEntry> infoGrid = new Grid<>();
            infoGrid.addColumn(GaebInfoTagReader.InfoEntry::section).setHeader("Bereich").setAutoWidth(true);
            infoGrid.addColumn(GaebInfoTagReader.InfoEntry::label).setHeader("Feld").setAutoWidth(true).setFlexGrow(1);
            infoGrid.addColumn(GaebInfoTagReader.InfoEntry::value).setHeader("Wert").setFlexGrow(2);
            infoGrid.setItems(infoEntries);
            infoGrid.setAllRowsVisible(true);
            content.add(new H3("Weitere Informationen aus der LV-Datei"), infoGrid);
        }
        content.setSizeFull();
        content.getStyle().set("overflow", "auto");

        Button save =  new Button("Änderungen speichern", e -> {
            try {
                List<NewLvOzLevelCommand> ozLevels = new ArrayList<>();
                for (int i = 0; i < ozRows.size(); i++) {
                    OzLevelRow row = ozRows.get(i);
                    ozLevels.add(new NewLvOzLevelCommand(
                            i + 1,
                            row.labelField().getValue(),
                            intValueOrDefault(row.digitsField().getValue(), 4),
                            intValueOrDefault(row.stepField().getValue(), 1),
                            row.fillField().getValue()));
                }
                NewLvCreationCommand command = new NewLvCreationCommand(
                        namePrjField.getValue(), lblPrjField.getValue(), boqIdField.getValue(),
                        nameSelect.getValue(), lblBoqSelect.getValue(), selectedId(ownerSelect),
                        selectedId(siteSelect), curSelect.getValue(), curLblSelect.getValue(),
                        cpvCodeSelect.getValue(), bidDateField.getValue(), openDateField.getValue(),
                        openTimeField.getValue(), cnstStartField.getValue(), cnstEndField.getValue(),
                        evalEndField.getValue(), submLocField.getValue(), warrDurField.getValue(),
                        warrUnitField.getValue(), contrNoField.getValue(), contrDateField.getValue(),
                        selectedId(requesterSelect), catSelect.getValue(), ozLevels);
                editorApplicationService.updateDocumentMetadata(currentDocumentId, command);
                reloadPositions();
                Notification.show("LV-Informationen gespeichert.");
                dialog.close();
            } catch (Exception ex) {
                Notification.show("Fehler beim Speichern: " + ex.getMessage());
            }
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.add(content);
        dialog.getFooter().add(new HorizontalLayout(save, new Button("Abbrechen", e -> dialog.close())));
        dialog.open();
    }

    private void rebuildOzRows(List<OzLevelRow> rows, VerticalLayout layout, Integer levelCount) {
        int normalizedCount = levelCount == null ? 1 : Math.max(1, levelCount);
        rows.clear();
        layout.removeAll();
        for (int i = 1; i <= normalizedCount; i++) {
            TextField label = new TextField("Bezeichnung");
            label.setValue("Ebene " + i);
            IntegerField digits = new IntegerField("Stellenanzahl");
            digits.setMin(1);
            digits.setValue(4);
            IntegerField step = new IntegerField("Schrittweite");
            step.setMin(1);
            step.setValue(1);
            TextField fill = new TextField("Füllsymbol");
            fill.setValue("0");
            FormLayout rowLayout = new FormLayout(label, digits, step, fill);
            rowLayout.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 4));
            layout.add(new H4("Stufe " + i), rowLayout);
            rows.add(new OzLevelRow(label, digits, step, fill));
        }
    }

    private Select<String> selectWithOptions(String label, List<String> values) {
        Select<String> select = new Select<>();
        select.setLabel(label);
        select.setItems(values);
        if (!values.isEmpty()) {
            select.setValue(values.get(0));
        }
        return select;
    }

    private Select<String> selectWithExistingOption(String label, List<String> values, String currentValue) {
        List<String> options = new ArrayList<>(values);
        if (currentValue != null && !currentValue.isBlank() && !options.contains(currentValue)) {
            options.add(currentValue);
        }
        Select<String> select = new Select<>();
        select.setLabel(label);
        select.setItems(options);
        if (currentValue != null && !currentValue.isBlank()) {
            select.setValue(currentValue);
        }
        return select;
    }

    private Select<NamedMasterData> createMasterDataSelect(String label, List<NamedMasterData> values) {
        Select<NamedMasterData> select = new Select<>();
        select.setLabel(label);
        select.setItems(values);
        select.setItemLabelGenerator(NamedMasterData::name);
        return select;
    }

    private NamedMasterData findMasterData(List<NamedMasterData> values, UUID id) {
        if (id == null) {
            return null;
        }
        return values.stream().filter(value -> value.id().equals(id)).findFirst().orElse(null);
    }

    private void configurePriceDisplay(TextField field) {
        field.setReadOnly(true);
        field.setWidthFull();
        field.setSuffixComponent(field == calculatedPriceField ? calculatedPriceCurrency
                : field == positionTotalPriceField ? positionTotalPriceCurrency : lvTotalPriceCurrency);
    }

    private String formatPrice(BigDecimal value) {
        DecimalFormat format = new DecimalFormat("0.00", DecimalFormatSymbols.getInstance(Locale.GERMANY));
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(value);
    }

    private Optional<BigDecimal> parseUnitPrice(String value) {
        return PriceNumberParser.parse(value)
                .map(price -> price.setScale(2, RoundingMode.HALF_UP));
    }

    private String resolveCurrencySymbol(String currencyCode) {
        if (currencyCode == null || currencyCode.isBlank()) {
            return "€";
        }
        try {
            return Currency.getInstance(currencyCode.trim().toUpperCase(Locale.ROOT))
                    .getSymbol(Locale.GERMANY);
        } catch (IllegalArgumentException ignored) {
            return currencyCode;
        }
    }

    private GaebAllowedUnitEntity findAllowedUnit(List<GaebAllowedUnitEntity> units, String unit) {
        if (unit == null || unit.isBlank()) {
            return null;
        }
        String normalized = GaebEditorSettingsService.normalizeUnitForComparison(unit);
        return units.stream()
                .filter(candidate -> GaebEditorSettingsService.normalizeUnitForComparison(candidate.getUnit())
                        .equals(normalized))
                .findFirst()
                .orElse(null);
    }

    private void updateInternalUnitPendingStyle() {
        GaebAllowedUnitEntity selected = internalUnitSelect.getValue();
        boolean assigned = selected != null && currentSavedInternalUnit != null
                && GaebEditorSettingsService.normalizeUnitForComparison(selected.getUnit())
                .equals(GaebEditorSettingsService.normalizeUnitForComparison(currentSavedInternalUnit));
        updateInternalMappingStyle(internalUnitContainer, assigned);
    }

    private void updateInternalServicePendingStyle() {
        GaebInternalServiceEntity selected = internalServiceSelect.getValue();
        boolean assigned = selected != null && currentSavedInternalServiceNumber != null
                && selected.getServiceNumber().equals(currentSavedInternalServiceNumber);
        updateInternalMappingStyle(internalServiceContainer, assigned);
    }

    private void updateInternalMappingStyle(Div container, boolean assigned) {
        container.getStyle().set("background-color", assigned
                ? "var(--lumo-success-color-10pct)"
                : "var(--lumo-error-color-10pct)");
        container.getStyle().set("border-radius", "var(--lumo-border-radius-m)");
        container.getStyle().set("padding", "var(--lumo-space-xs)");
    }

    private void updatePriceCurrencySuffixes() {
        calculatedPriceCurrency.setText(currentCurrencySymbol);
        positionTotalPriceCurrency.setText(currentCurrencySymbol);
        lvTotalPriceCurrency.setText(currentCurrencySymbol);
    }

    private UUID selectedId(Select<NamedMasterData> select) {
        NamedMasterData value = select.getValue();
        return value == null ? null : value.id();
    }

    private int intValueOrDefault(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private List<String> loadOptionValues(SettingOptionKey key) {
        return settingsService.loadOptions(key).stream()
                .map(v -> v.getOptionValue())
                .toList();
    }

    private void reloadPositions() {
        if (currentDocumentId == null) {
            return;
        }
        Optional<GaebDocumentEntity> document = editorApplicationService.loadDocument(currentDocumentId);
        document.ifPresent(value -> {
            currentDocumentEditable = value.isEditable();
            currentCurrencySymbol = resolveCurrencySymbol(value.getCur());
        });
        updatePriceCurrencySuffixes();

        List<GaebEditorPositionEntity> positions = editorApplicationService.loadPositions(currentDocumentId);
        if (!currentDocumentId.equals(expandedDocumentId)) {
            expandedPositionNumbers.clear();
            expandedDocumentId = currentDocumentId;
        }
        showAsHierarchy(positions);
        setUiState(currentDocumentEditable ? "editable" : "readOnly");
        lvTotalPriceField.setValue(formatPrice(positions.stream()
                .filter(position -> !position.isHierarchyStage())
                .map(position -> GaebPriceCalculator.totalFor(position.getQuantity(), position.getUnitPrice()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
        editMetadataButton.setEnabled(true);
        currentPosition = null;
        showPositionDetails(null);
        addButton.setEnabled(currentDocumentEditable && currentDocumentId != null);
        addStageButton.setEnabled(currentDocumentEditable && currentDocumentId != null);
    }

    private void reloadAndReselect(UUID positionId) {
        if (currentDocumentId == null) {
            return;
        }
        List<GaebEditorPositionEntity> positions = editorApplicationService.loadPositions(currentDocumentId);
        showAsHierarchy(positions);
        positions.stream()
                .filter(p -> p.getId().equals(positionId))
                .findFirst()
                .ifPresentOrElse(p -> {
                    positionGrid.select(p);
                    showPositionDetails(p);
                }, () -> showPositionDetails(null));
        addButton.setEnabled(currentDocumentEditable);
        addStageButton.setEnabled(currentDocumentEditable);
    }

    private void showAsHierarchy(List<GaebEditorPositionEntity> positions) {
        Map<String, GaebEditorPositionEntity> byNumber = new LinkedHashMap<>();
        for (GaebEditorPositionEntity p : positions) {
            if (p.getPositionNumber() != null) {
                byNumber.put(p.getPositionNumber(), p);
            }
        }

        Map<String, List<GaebEditorPositionEntity>> childrenByParentNumber = new LinkedHashMap<>();
        List<GaebEditorPositionEntity> roots = new ArrayList<>();

        for (GaebEditorPositionEntity p : positions) {
            String number = p.getPositionNumber();
            int lastDot = number == null ? -1 : number.lastIndexOf('.');
            String parentNumber = lastDot > 0 ? number.substring(0, lastDot) : null;

            if (parentNumber != null && byNumber.containsKey(parentNumber)) {
                childrenByParentNumber.computeIfAbsent(parentNumber, k -> new ArrayList<>()).add(p);
            } else {
                roots.add(p);
            }
        }

        positionGrid.setItems(roots, p -> childrenByParentNumber.getOrDefault(p.getPositionNumber(), List.of()));

        List<GaebEditorPositionEntity> toExpand = positions.stream()
                .filter(p -> expandedPositionNumbers.contains(p.getPositionNumber())
                        && childrenByParentNumber.containsKey(p.getPositionNumber()))
                .toList();
        positionGrid.expand(toExpand);
        positionCountInfo.setText(positions.stream().filter(p -> !p.isHierarchyStage()).count() + " Positionen");
    }

    private void updateLvTotalPrice() {
        if (currentDocumentId == null) {
            lvTotalPriceField.clear();
            return;
        }
        lvTotalPriceField.setValue(formatPrice(editorApplicationService.loadPositions(currentDocumentId).stream()
                .filter(position -> !position.isHierarchyStage())
                .map(position -> GaebPriceCalculator.totalFor(position.getQuantity(), position.getUnitPrice()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    private void updateCalculatedPositionPrice() {
        if (currentPosition == null || currentPosition.isHierarchyStage()) {
            positionTotalPriceField.clear();
            return;
        }
        BigDecimal quantity = PriceNumberParser.parse(quantityField.getValue()).orElse(null);
        BigDecimal unitPrice = parseUnitPrice(unitPriceField.getValue()).orElse(null);
        positionTotalPriceField.setValue(formatPrice(GaebPriceCalculator.totalFor(quantity, unitPrice)));
    }

    private void showPositionDetails(GaebEditorPositionEntity position) {
        currentPosition = position;
        if (position == null) {
            ordnungszahlField.setVisible(true);
            quantityField.setVisible(true);
            unitField.setVisible(true);
            unitPriceField.setVisible(true);
            calculatedPriceField.setVisible(true);
            positionTotalPriceField.setVisible(true);
            lvTotalPriceField.setVisible(true);
            ordnungszahlField.clear();
            quantityField.clear();
            unitField.clear();
            unitPriceField.clear();
            calculatedPriceField.clear();
            shortTextField.clear();
            longTextField.clear();
            textAdditionField.clear();
            textAdditionField.setVisible(false);
            internalUnitContainer.setVisible(false);
            internalUnitSelect.clear();
            internalUnitSelect.setItems(List.of());
            currentSavedInternalUnit = null;
            internalServiceContainer.setVisible(false);
            internalServiceSelect.clear();
            internalServiceSelect.setItems(List.of());
            currentSavedInternalServiceNumber = null;
            shortTextField.setLabel("Kurztext");
            shortTextField.setVisible(true);
            longTextField.setVisible(true);
            internalMappingsRow.setVisible(true);
            textAdditionField.setVisible(true);
            lvTotalPriceField.setLabel("Gesamtpreis LV");
            updateLvTotalPrice();
            updateInternalUnitPendingStyle();
            updateInternalServicePendingStyle();
            setDetailEnabled(false);
            return;
        }

        ordnungszahlField.setValue(nullToEmpty(position.getPositionNumber()));
        quantityField.setValue(position.getQuantity() == null ? "" : position.getQuantity().toPlainString());
        unitField.setValue(nullToEmpty(position.getUnit()));
        unitPriceField.setValue(position.getUnitPrice() == null ? "" : formatPrice(position.getUnitPrice()));
        calculatedPriceField.clear();
        updateLvTotalPrice();
        shortTextField.setValue(nullToEmpty(position.getShortText()));
        longTextField.setValue(nullToEmpty(position.getLongText()));

        List<GaebEditorTextComplementEntity> complements = editorApplicationService.loadTextComplements(position.getId());
        textAdditionField.setValue(complements.isEmpty() ? "" : nullToEmpty(complements.get(0).getBody()));
        textAdditionField.setVisible(!complements.isEmpty());
        List<GaebAllowedUnitEntity> allowedUnits = settingsService.loadAllowedUnits();
        internalUnitContainer.setVisible(true);
        internalUnitSelect.setItems(allowedUnits);
        currentSavedInternalUnit = position.getInternalUnit();
        GaebAllowedUnitEntity mappedUnit = findAllowedUnit(allowedUnits, currentSavedInternalUnit);
        if (mappedUnit == null) {
            mappedUnit = findAllowedUnit(allowedUnits, position.getUnit());
        }
        internalUnitSelect.setValue(mappedUnit);
        internalUnitSelect.setEnabled(true);
        updateInternalUnitPendingStyle();
        List<GaebInternalServiceEntity> internalServices = settingsService.loadInternalServices();
        internalServiceContainer.setVisible(true);
        internalServiceSelect.setItems(internalServices);
        currentSavedInternalServiceNumber = position.getInternalServiceNumber();
        GaebInternalServiceEntity mappedService = internalServices.stream()
                .filter(service -> service.getServiceNumber().equals(currentSavedInternalServiceNumber))
                .findFirst()
                .orElse(null);
        internalServiceSelect.setValue(mappedService);
        internalServiceSelect.setEnabled(true);
        updateInternalServicePendingStyle();
        if (position.isHierarchyStage()) {
            ordnungszahlField.setVisible(false);
            quantityField.setVisible(false);
            unitField.setVisible(false);
            unitPriceField.setVisible(false);
            calculatedPriceField.setVisible(false);
            positionTotalPriceField.setVisible(false);
            lvTotalPriceField.setVisible(true);
            lvTotalPriceField.setLabel("Gesamtpreis Stufe");
            BigDecimal stageTotal = hierarchyStageTotal(position);
            lvTotalPriceField.setValue(formatPrice(stageTotal));
            shortTextField.setLabel("Text der Stufe");
            longTextField.setVisible(false);
            internalMappingsRow.setVisible(false);
            textAdditionField.setVisible(false);
        } else {
            ordnungszahlField.setVisible(true);
            quantityField.setVisible(true);
            unitField.setVisible(true);
            unitPriceField.setVisible(true);
            calculatedPriceField.setVisible(true);
            positionTotalPriceField.setVisible(true);
            lvTotalPriceField.setVisible(true);
            lvTotalPriceField.setLabel("Gesamtpreis LV");
            updateLvTotalPrice();
            updateCalculatedPositionPrice();
            longTextField.setVisible(true);
            internalMappingsRow.setVisible(true);
            textAdditionField.setVisible(!editorApplicationService.loadTextComplements(position.getId()).isEmpty());
        }
        setDetailEnabled(true);
    }

    private BigDecimal hierarchyStageTotal(GaebEditorPositionEntity hierarchyStage) {
        String prefix = hierarchyStage.getPositionNumber() + ".";
        return editorApplicationService.loadPositions(currentDocumentId).stream()
                .filter(position -> position.getBoqIndex() == hierarchyStage.getBoqIndex())
                .filter(position -> !position.isHierarchyStage())
                .filter(position -> position.getPositionNumber() != null
                        && position.getPositionNumber().startsWith(prefix))
                .map(position -> GaebPriceCalculator.totalFor(position.getQuantity(), position.getUnitPrice()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void setDetailEnabled(boolean enabled) {
        boolean selected = enabled;
        boolean editableMode = selected && currentDocumentEditable;

        ordnungszahlField.setEnabled(editableMode);
        quantityField.setEnabled(editableMode);
        unitField.setEnabled(editableMode);
        shortTextField.setEnabled(editableMode);
        longTextField.setEnabled(editableMode);

        unitPriceField.setEnabled(selected);
        internalUnitSelect.setEnabled(selected);
        internalServiceSelect.setEnabled(selected);
        textAdditionField.setEnabled(selected);
        saveButton.setEnabled(selected);
        deleteButton.setEnabled(editableMode);
        copyButton.setEnabled(editableMode);
        addButton.setEnabled(currentDocumentEditable && currentDocumentId != null);
        addStageButton.setEnabled(currentDocumentEditable && currentDocumentId != null);
        moveUpButton.setEnabled(editableMode);
        moveDownButton.setEnabled(editableMode);
    }

    private void saveCurrentPosition() {
        if (currentPosition == null) {
            return;
        }
        setUiState("saving");
        UUID positionId = currentPosition.getId();
        if (currentPosition.isHierarchyStage()) {
            try {
                editorApplicationService.updateHierarchyStageText(
                        currentDocumentId, positionId, shortTextField.getValue());
                Notification.show("Stufe gespeichert.");
                setUiState("saved");
                reloadAndReselect(positionId);
            } catch (Exception ex) {
                setUiState("validationError");
                Notification.show("Fehler beim Speichern der Stufe: " + ex.getMessage());
            }
            return;
        }
        Optional<BigDecimal> quantity = PriceNumberParser.parse(quantityField.getValue());
        Optional<BigDecimal> unitPrice = parseUnitPrice(unitPriceField.getValue());

        try {
            editorApplicationService.updatePosition(
                    currentDocumentId,
                    positionId,
                    new PositionUpdateCommand(
                            ordnungszahlField.getValue(),
                            quantity.orElse(null),
                            unitField.getValue(),
                            shortTextField.getValue(),
                            longTextField.getValue(),
                            unitPrice.orElse(null),
                            textAdditionField.isVisible() ? textAdditionField.getValue() : null,
                            internalUnitSelect.getValue() == null ? null : internalUnitSelect.getValue().getUnit(),
                            true,
                            internalServiceSelect.getValue() == null
                                    ? null
                                    : internalServiceSelect.getValue().getServiceNumber(),
                            true
                    ));

            Notification.show("Position gespeichert.");
            setUiState("saved");
            reloadAndReselect(positionId);
        } catch (IllegalArgumentException ex) {
            setUiState("validationError");
            Notification.show("Validierungsfehler: " + ex.getMessage());
        } catch (Exception ex) {
            setUiState("validationError");
            Notification.show("Fehler beim Speichern: " + ex.getMessage());
        }
    }

    private void deleteCurrentPosition() {
        if (currentPosition == null) {
            return;
        }
        UUID positionId = currentPosition.getId();
        int descendantCount = editorApplicationService.countPositionDescendants(currentDocumentId, positionId);
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(currentPosition.isHierarchyStage()
                ? "Stufe löschen?"
                : descendantCount > 0 ? "Titel und untergeordnete Positionen löschen?" : "Position löschen?");
        Span confirmation = descendantCount > 0
                ? new Span("Dieser Eintrag enthält " + descendantCount
                        + " untergeordnete Einträge. Wenn Sie fortfahren, werden der Eintrag und alle "
                        + "darunterliegenden Stufen und Positionen gelöscht.")
                : new Span((currentPosition.isHierarchyStage() ? "Stufe " : "Position ")
                        + nullToEmpty(currentPosition.getPositionNumber())
                        + " wirklich löschen?");
        Button delete = new Button("OK", e -> {
            setUiState("saving");
            try {
                editorApplicationService.deletePosition(currentDocumentId, positionId);
                dialog.close();
                Notification.show(descendantCount > 0
                        ? "Stufe und untergeordnete Einträge gelöscht."
                        : currentPosition.isHierarchyStage() ? "Stufe gelöscht." : "Position gelöscht.");
                setUiState("saved");
                reloadPositions();
            } catch (Exception ex) {
                setUiState("validationError");
                Notification.show("Fehler beim Löschen: " + ex.getMessage());
            }
        });
        delete.addThemeVariants(ButtonVariant.LUMO_ERROR);
        Button cancel = new Button("Abbrechen", e -> dialog.close());
        dialog.add(new VerticalLayout(confirmation, new HorizontalLayout(delete, cancel)));
        dialog.open();
    }

    private void moveCurrentPosition(int direction) {
        if (currentPosition == null) {
            return;
        }
        UUID positionId = currentPosition.getId();
        String entryName = currentPosition.isHierarchyStage() ? "Stufe" : "Position";
        setUiState("saving");
        try {
            boolean moved = editorApplicationService.movePosition(currentDocumentId, positionId, direction);
            if (moved) {
                Notification.show(direction < 0
                        ? entryName + " nach oben verschoben."
                        : entryName + " nach unten verschoben.");
                setUiState("saved");
                reloadAndReselect(positionId);
            } else {
                setUiState("saved");
                Notification.show(direction < 0
                        ? entryName + " ist bereits der erste Eintrag in diesem Abschnitt."
                        : entryName + " ist bereits der letzte Eintrag in diesem Abschnitt.");
            }
        } catch (Exception ex) {
            setUiState("validationError");
            Notification.show("Fehler beim Verschieben: " + ex.getMessage());
        }
    }

    private void openAddPositionDialog() {
        if (!currentDocumentEditable || currentDocumentId == null) {
            return;
        }
        List<GaebDocumentOzLevelEntity> ozLevels = editorApplicationService.loadOzLevels(currentDocumentId);
        if (ozLevels.isEmpty()) {
            Notification.show("Für dieses LV ist keine OZ-Hierarchie eingerichtet.");
            return;
        }
        int positionHierarchyLevelCount = Math.max(0, ozLevels.size() - 1);
        if (currentPosition == null && positionHierarchyLevelCount > 0) {
            Notification.show("Bitte links die Stufe markieren, in der die Position angelegt werden soll.");
            return;
        }
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Position hinzufügen");

        VerticalLayout positionContent = new VerticalLayout();
        positionContent.setPadding(false);
        positionContent.setSpacing(true);
        VerticalLayout positionHierarchyFields = new VerticalLayout();
        positionHierarchyFields.setPadding(false);
        positionHierarchyFields.setSpacing(false);
        List<TextField> positionHierarchyValues = new ArrayList<>();
        String[] selectedSegments = currentPosition == null
                ? new String[0]
                : nullToEmpty(currentPosition.getPositionNumber()).split("\\.");
        int selectedHierarchyLevels = currentPosition == null
                ? 0
                : Math.min(positionHierarchyLevelCount,
                        currentPosition.isHierarchyStage() ? selectedSegments.length : Math.max(0, selectedSegments.length - 1));
        if (selectedHierarchyLevels < positionHierarchyLevelCount) {
            Notification.show("Bitte links eine Stufe der untersten Ebene markieren.");
            return;
        }
        for (int i = 0; i < positionHierarchyLevelCount; i++) {
            GaebDocumentOzLevelEntity level = ozLevels.get(i);
            String label = level.getLevelLabel() == null || level.getLevelLabel().isBlank()
                    ? "Stufe " + (i + 1)
                    : level.getLevelLabel();
            TextField valueField = new TextField(label);
            valueField.setWidthFull();
            valueField.setValue(selectedSegments[i]);
            valueField.setReadOnly(true);
            positionHierarchyValues.add(valueField);
            positionHierarchyFields.add(valueField);
        }

        TextField positionNumberField = new TextField("Positionsnummer (Item RNoPart)");
        positionNumberField.setRequiredIndicatorVisible(true);
        positionNumberField.setWidthFull();
        positionContent.add(new H3("Stufen"), positionHierarchyFields, positionNumberField);

        TextField qtyField = new TextField("Menge");
        TextField unitFieldDialog = new TextField("Einheit");
        TextArea shortField = new TextArea("Kurztext");
        TextArea longField = new TextArea("Langtext");
        TextField priceField = new TextField("Einheitspreis");

        Select<GaebAllowedUnitEntity> dialogUnitSelect = new Select<>();
        dialogUnitSelect.setLabel("Zugeordnete Einheit");
        dialogUnitSelect.setPlaceholder("Zugelassene Einheit auswählen");
        dialogUnitSelect.setEmptySelectionAllowed(true);
        dialogUnitSelect.setItems(settingsService.loadAllowedUnits());
        dialogUnitSelect.setItemLabelGenerator(unit -> unit == null
                ? ""
                : unit.getUnit() + " (Dimension " + unit.getDimension() + ")");
        dialogUnitSelect.setWidthFull();
        dialogUnitSelect.addValueChangeListener(event -> {
            if (event.getValue() != null && (unitFieldDialog.getValue() == null || unitFieldDialog.getValue().isBlank())) {
                unitFieldDialog.setValue(event.getValue().getUnit());
            }
        });
        Select<GaebInternalServiceEntity> dialogServiceSelect = new Select<>();
        dialogServiceSelect.setLabel("Zugeordnete Leistung");
        dialogServiceSelect.setPlaceholder("Interne Leistung auswählen");
        dialogServiceSelect.setEmptySelectionAllowed(true);
        dialogServiceSelect.setItems(settingsService.loadInternalServices());
        dialogServiceSelect.setItemLabelGenerator(service -> service == null
                ? ""
                : service.getServiceNumber() + " - " + service.getShortText());
        dialogServiceSelect.setWidthFull();
        dialogServiceSelect.addValueChangeListener(event -> {
            GaebInternalServiceEntity selected = event.getValue();
            if (selected != null && shortField.getValue().isBlank() && longField.getValue().isBlank()) {
                shortField.setValue(nullToEmpty(selected.getShortText()));
                longField.setValue(nullToEmpty(selected.getLongText()));
            }
        });
        positionContent.add(qtyField, unitFieldDialog, dialogUnitSelect, dialogServiceSelect,
                shortField, longField, priceField);

        if (currentPosition != null) {
            updateNextPositionNumber(positionHierarchyValues, positionNumberField, ozLevels.size());
        }

        Button create = new Button("Hinzufügen", event -> createPositionFromDialog(dialog, positionHierarchyValues,
                positionNumberField, qtyField, unitFieldDialog, shortField, longField, priceField,
                dialogUnitSelect, dialogServiceSelect));
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancel = new Button("Abbrechen", e -> dialog.close());
        Span target = new Span("Wird angelegt in Stufe: " + (positionHierarchyLevelCount == 0
                ? "(oberste Ebene)"
                : String.join(".", positionHierarchyValues.stream().map(TextField::getValue).toList())));
        VerticalLayout content = new VerticalLayout(positionContent, target);
        content.setPadding(false);
        content.setSpacing(true);
        dialog.add(content);
        dialog.getFooter().add(new HorizontalLayout(create, cancel));
        dialog.open();
    }

    private void openAddStageDialog() {
        if (!currentDocumentEditable || currentDocumentId == null) {
            return;
        }
        List<GaebDocumentOzLevelEntity> ozLevels = editorApplicationService.loadOzLevels(currentDocumentId);
        if (ozLevels.isEmpty()) {
            Notification.show("Für dieses LV ist keine OZ-Hierarchie eingerichtet.");
            return;
        }
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Stufe anlegen");
        String[] selectedSegments = currentPosition == null
                ? new String[0]
                : nullToEmpty(currentPosition.getPositionNumber()).split("\\.");

        VerticalLayout hierarchyContent = new VerticalLayout();
        hierarchyContent.setPadding(false);
        hierarchyContent.setSpacing(false);
        hierarchyContent.add(new H3("Stufen"));
        List<TextField> stageNumberFields = new ArrayList<>();
        List<TextField> stageTextFields = new ArrayList<>();
        List<GaebEditorPositionEntity> existingPositions = editorApplicationService.loadPositions(currentDocumentId);
        int existingStageDepth = currentPosition == null
                ? 0
                : Math.min(ozLevels.size(),
                        currentPosition.isHierarchyStage() ? selectedSegments.length : Math.max(0, selectedSegments.length - 1));
        for (int i = 0; i < ozLevels.size(); i++) {
            GaebDocumentOzLevelEntity level = ozLevels.get(i);
            String label = level.getLevelLabel() == null || level.getLevelLabel().isBlank()
                    ? "Stufe " + (i + 1)
                    : level.getLevelLabel();
            TextField numberField = new TextField(label + " - Nummer");
            TextField textField = new TextField(label + " - Text");
            numberField.setWidthFull();
            textField.setWidthFull();
            if (i < existingStageDepth) {
                numberField.setValue(selectedSegments[i]);
            }
            numberField.addValueChangeListener(event -> updateHierarchyStageTextFields(
                    stageNumberFields, stageTextFields, existingPositions));
            stageNumberFields.add(numberField);
            stageTextFields.add(textField);
            hierarchyContent.add(new HorizontalLayout(numberField, textField));
        }
        updateHierarchyStageTextFields(stageNumberFields, stageTextFields, existingPositions);

        Button create = new Button("Anlegen", event -> createHierarchyStagesFromDialog(
                dialog, stageNumberFields, stageTextFields, existingPositions));
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancel = new Button("Abbrechen", e -> dialog.close());
        VerticalLayout content = new VerticalLayout(hierarchyContent);
        content.setPadding(false);
        content.setSpacing(true);
        dialog.add(content);
        dialog.getFooter().add(new HorizontalLayout(create, cancel));
        dialog.open();
    }

    private void updateHierarchyStageTextFields(
            List<TextField> numberFields,
            List<TextField> textFields,
            List<GaebEditorPositionEntity> existingPositions) {
        List<String> segments = new ArrayList<>();
        for (int i = 0; i < numberFields.size(); i++) {
            String number = numberFields.get(i).getValue() == null ? "" : numberFields.get(i).getValue().trim();
            TextField textField = textFields.get(i);
            if (number.isEmpty() || segments.size() != i) {
                textField.clear();
                textField.setEnabled(false);
                if (!number.isEmpty()) {
                    numberFields.get(i).setInvalid(true);
                    numberFields.get(i).setErrorMessage("Vorherige Stufen müssen angegeben werden.");
                } else {
                    numberFields.get(i).setInvalid(false);
                }
                continue;
            }
            numberFields.get(i).setInvalid(false);
            segments.add(number);
            String fullNumber = String.join(".", segments);
            boolean existingStage = existingPositions.stream()
                    .anyMatch(position -> position.isHierarchyStage()
                            && fullNumber.equals(position.getPositionNumber()));
            textField.setEnabled(!existingStage);
            if (existingStage) {
                textField.clear();
            }
        }
    }

    private void updateNextPositionNumber(
            List<TextField> hierarchyValues, TextField positionNumberField, int positionLevel) {
        if (currentPosition == null) {
            positionNumberField.clear();
            return;
        }
        List<String> parentSegments = new ArrayList<>();
        for (TextField field : hierarchyValues) {
            String value = field.getValue() == null ? "" : field.getValue().trim();
            if (value.isEmpty()) {
                positionNumberField.clear();
                return;
            }
            parentSegments.add(value);
        }
        String parentNumber = String.join(".", parentSegments);
        try {
            String nextNumber = editorApplicationService.generateNextOz(
                    currentDocumentId, parentNumber, positionLevel, 1, currentPosition.getBoqIndex());
            positionNumberField.setValue(nextNumber.substring(parentNumber.isBlank() ? 0 : parentNumber.length() + 1));
        } catch (Exception ex) {
            positionNumberField.clear();
            Notification.show("Fehler bei der nächsten Positionsnummer: " + ex.getMessage());
        }
    }

    private void createPositionFromDialog(
            Dialog dialog,
            List<TextField> hierarchyValues,
            TextField positionNumberField,
            TextField qtyField,
            TextField unitField,
            TextArea shortField,
            TextArea longField,
            TextField priceField,
            Select<GaebAllowedUnitEntity> unitSelect,
            Select<GaebInternalServiceEntity> serviceSelect) {
        String positionNumber = positionNumberField.getValue() == null ? "" : positionNumberField.getValue().trim();
        if (positionNumber.isEmpty()) {
            positionNumberField.setInvalid(true);
            positionNumberField.setErrorMessage("Bitte eine Positionsnummer eingeben.");
            return;
        }
        List<String> segments = new ArrayList<>();
        for (TextField field : hierarchyValues) {
            String segment = field.getValue() == null ? "" : field.getValue().trim();
            if (segment.isEmpty()) {
                field.setInvalid(true);
                field.setErrorMessage("Bitte einen Wert für diese Stufe eingeben.");
                return;
            }
            field.setInvalid(false);
            segments.add(segment);
        }
        segments.add(positionNumber);
        setUiState("saving");
        try {
            GaebEditorPositionEntity created = editorApplicationService.createPosition(
                    currentDocumentId,
                    currentPosition == null ? null : currentPosition.getId(),
                    new PositionCreateCommand(
                            String.join(".", segments),
                            PriceNumberParser.parse(qtyField.getValue()).orElse(null),
                            unitField.getValue(),
                            shortField.getValue(),
                            longField.getValue(),
                            parseUnitPrice(priceField.getValue()).orElse(null),
                            null));
            dialog.close();
            if (unitSelect.getValue() != null || serviceSelect.getValue() != null) {
                editorApplicationService.updatePosition(currentDocumentId, created.getId(),
                        new PositionUpdateCommand(null, null, null, null, null, null, null,
                                unitSelect.getValue() == null ? null : unitSelect.getValue().getUnit(),
                                unitSelect.getValue() != null,
                                serviceSelect.getValue() == null ? null : serviceSelect.getValue().getServiceNumber(),
                                serviceSelect.getValue() != null));
            }
            Notification.show("Position angelegt.");
            setUiState("saved");
            reloadAndReselect(created.getId());
        } catch (Exception ex) {
            setUiState("validationError");
            Notification.show("Fehler beim Anlegen der Position: " + ex.getMessage());
        }
    }

    private void createHierarchyStagesFromDialog(
            Dialog dialog,
            List<TextField> numberFields,
            List<TextField> textFields,
            List<GaebEditorPositionEntity> existingPositions) {
        List<HierarchyStageCreateCommand> commands = new ArrayList<>();
        List<String> segments = new ArrayList<>();
        for (int i = 0; i < numberFields.size(); i++) {
            String number = numberFields.get(i).getValue() == null ? "" : numberFields.get(i).getValue().trim();
            if (!number.isEmpty()) {
                if (segments.size() != i) {
                    numberFields.get(i).setInvalid(true);
                    numberFields.get(i).setErrorMessage("Vorherige Stufen müssen angegeben werden.");
                    return;
                }
                segments.add(number);
                String fullNumber = String.join(".", segments);
                boolean existingStage = existingPositions.stream()
                        .anyMatch(position -> position.isHierarchyStage()
                                && fullNumber.equals(position.getPositionNumber()));
                if (!existingStage) {
                    String text = textFields.get(i).getValue() == null ? "" : textFields.get(i).getValue().trim();
                    if (text.isEmpty()) {
                        textFields.get(i).setInvalid(true);
                        textFields.get(i).setErrorMessage("Bitte einen Text für die neue Stufe eingeben.");
                        return;
                    }
                    commands.add(new HierarchyStageCreateCommand(fullNumber, text));
                }
            }
        }
        if (commands.isEmpty()) {
            Notification.show("Bitte mindestens eine neue Stufe mit Nummer und Text eingeben.");
            return;
        }
        setUiState("saving");
        try {
            List<GaebEditorPositionEntity> created = editorApplicationService.createHierarchyStages(
                    currentDocumentId,
                    currentPosition == null ? null : currentPosition.getId(),
                    commands);
            dialog.close();
            Notification.show(created.size() == 1
                    ? "Stufe angelegt."
                    : created.size() + " Stufen angelegt.");
            setUiState("saved");
            reloadAndReselect(created.get(created.size() - 1).getId());
        } catch (Exception ex) {
            setUiState("validationError");
            Notification.show("Fehler beim Anlegen der Stufe: " + ex.getMessage());
        }
    }

    private void openCopyDialog() {
        if (currentPosition == null) {
            return;
        }

        Dialog dialog = new Dialog();
        String entryName = currentPosition.isHierarchyStage() ? "Stufe" : "Position";
        dialog.setHeaderTitle(entryName + " kopieren");

        TextField newNumberField = new TextField(
                currentPosition.isHierarchyStage() ? "Nummer der Kopie" : "Ordnungszahl der Kopie");
        newNumberField.setValue(nullToEmpty(currentPosition.getPositionNumber()) + "-Kopie");
        newNumberField.setWidthFull();

        Button confirm = new Button("Kopieren", e -> {
            setUiState("saving");
            try {
                GaebEditorPositionEntity copy = editorApplicationService.copyPosition(
                        currentDocumentId, currentPosition.getId(), newNumberField.getValue());
                dialog.close();
                Notification.show(entryName + " kopiert.");
                setUiState("saved");
                reloadAndReselect(copy.getId());
            } catch (Exception ex) {
                setUiState("validationError");
                Notification.show("Fehler beim Kopieren: " + ex.getMessage());
            }
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancel = new Button("Abbrechen", e -> dialog.close());

        VerticalLayout content = new VerticalLayout(newNumberField, new HorizontalLayout(confirm, cancel));
        content.setPadding(false);
        dialog.add(content);
        dialog.open();
    }

    private void updateOriginalDownloadResource() {
        if (currentDocumentId == null) {
            originalDownloadAnchor.getElement().removeAttribute("href");
            return;
        }
        UUID documentId = currentDocumentId;
        String downloadName = currentFileName == null ? "original.xml" : currentFileName;

        StreamResource resource = new StreamResource(downloadName, () ->
                new ByteArrayInputStream(editorApplicationService.exportOriginalBytes(documentId)));
        originalDownloadAnchor.setHref(resource);
    }

    private void setExportFormat(GaebDocumentEntity document) {
        formatSelect.setValue(GaebExportFormat.fromSchemaVersion(
                GaebSchemaVersion.fromString(document.getGaebVersion())));
        formatSelect.setEnabled(true);
        updateExportAvailability();
    }

    private void updateExportAvailability() {
        if (currentDocumentId == null || formatSelect.getValue() == null) {
            exportButton.setEnabled(false);
            exportAnchor.getElement().removeAttribute("href");
            return;
        }

        UUID documentId = currentDocumentId;
        GaebExportFormat format = formatSelect.getValue();
        GaebDocumentEntity document = editorApplicationService.loadDocument(documentId).orElseThrow();
        String baseName = stripExtension(currentFileName);
        StreamResource resource = new StreamResource(baseName + format.getFileExtension(), () -> {
            List<GaebEditorPositionEntity> positions = editorApplicationService.loadPositions(documentId);
            if (format == GaebExportFormat.PDF) {
                List<GaebPosition> exportPositions = positions.stream()
                        .map(this::toExportGaebPosition)
                        .toList();
                return new ByteArrayInputStream(
                        gaebPdfExportService.export(exportPositions, document.getProjectName()));
            }

            List<GaebPosition> exportPositions = positions.stream()
                    .map(this::toExportGaebPosition)
                    .toList();
            byte[] updatedXml = gaebExportService.exportCurrentState(
                    editorApplicationService.exportOriginalBytes(documentId), exportPositions);
            return new ByteArrayInputStream(
                    gaebFormatConverter.convert(updatedXml, format.getGaebVersion()));
        });
        exportAnchor.setHref(resource);
        exportButton.setEnabled(true);
    }

    private GaebPosition toGaebPosition(GaebEditorPositionEntity entity) {
        GaebPosition position = new GaebPosition();
        position.setNumber(entity.getPositionNumber());
        position.setShortText(entity.getShortText());
        position.setLongText(entity.getLongText());
        position.setQuantity(entity.getQuantity());
        position.setUnit(entity.getUnit());
        position.setUnitPrice(entity.getUnitPrice());
        position.setHierarchyStage(entity.isHierarchyStage());
        return position;
    }

    private GaebPosition toExportGaebPosition(GaebEditorPositionEntity entity) {
        GaebPosition position = toGaebPosition(entity);
        position.setOriginalNumber(entity.getOriginalPositionNumber());
        List<GaebTextComplement> complements = editorApplicationService.loadTextComplements(entity.getId()).stream()
                .map(stored -> {
                    GaebTextComplement complement = new GaebTextComplement();
                    complement.setMarkLabel(stored.getMarkLabel());
                    complement.setCaption(stored.getCaption());
                    complement.setBody(stored.getBody());
                    complement.setPlaceholder(stored.getPlaceholder());
                    complement.setTail(stored.getTail());
                    complement.setRequired(stored.isRequired());
                    return complement;
                })
                .toList();
        position.setBidderTextComplements(complements);
        return position;
    }

    private String stripExtension(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "export";
        }
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    private String formatNumber(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        List<String> documentIds = event.getLocation().getQueryParameters().getParameters().get("documentId");
        if (documentIds == null || documentIds.isEmpty()) {
            return;
        }
        try {
            UUID documentId = UUID.fromString(documentIds.get(0));
            if (documentId.equals(currentDocumentId)) {
                return;
            }
            editorApplicationService.loadDocument(documentId).ifPresent(document -> {
                setUiState("loading");
                currentDocumentId = document.getId();
                currentDocumentEditable = document.isEditable();
                suppressEditableChangeEvent = true;
                editableCheckbox.setValue(document.isEditable());
                suppressEditableChangeEvent = false;
                currentFileName = document.getOriginalFilename() != null
                        ? document.getOriginalFilename()
                        : document.getWorkingFilename();
                reloadPositions();
                originalDownloadButton.setEnabled(true);
                updateOriginalDownloadResource();
                setExportFormat(document);
            });
        } catch (IllegalArgumentException ignored) {
            Notification.show("Ungültige Dokument-ID.");
        }
    }

    private void setUiState(String state) {
        getElement().setAttribute("data-editor-state", state);
    }

    private void onEditableModeToggle(boolean editable) {
        if (suppressEditableChangeEvent) {
            return;
        }
        if (currentDocumentId == null) {
            return;
        }
        setUiState("saving");
        try {
            GaebDocumentEntity updated = editorApplicationService.setEditableMode(currentDocumentId, editable);
            currentDocumentEditable = updated.isEditable();
            Notification.show(currentDocumentEditable ? "LV ist jetzt änderbar." : "LV ist jetzt nicht änderbar.");
            setUiState(currentDocumentEditable ? "editable" : "readOnly");
            reloadPositions();
        } catch (Exception ex) {
            setUiState("validationError");
            suppressEditableChangeEvent = true;
            editableCheckbox.setValue(currentDocumentEditable);
            suppressEditableChangeEvent = false;
            Notification.show("Fehler beim Umschalten: " + ex.getMessage());
        }
    }

    private record OzLevelRow(TextField labelField,
                              IntegerField digitsField,
                              IntegerField stepField,
                              TextField fillField) {
    }
}

package com.example.gaebviewer.ui;

import com.example.gaebviewer.application.gaeb.GaebHierarchyLevel;
import com.example.gaebviewer.application.editor.AreaCreateCommand;
import com.example.gaebviewer.application.editor.EditorApplicationService;
import com.example.gaebviewer.application.editor.GaebEditorSettingsService;
import com.example.gaebviewer.application.editor.GaebMasterDataService;
import com.example.gaebviewer.application.editor.NamedMasterData;
import com.example.gaebviewer.application.editor.NewLvCreationCommand;
import com.example.gaebviewer.application.editor.NewLvOzLevelCommand;
import com.example.gaebviewer.application.editor.OzFormattingService;
import com.example.gaebviewer.application.editor.PositionCreateCommand;
import com.example.gaebviewer.application.editor.PositionUpdateCommand;
import com.example.gaebviewer.application.gaeb.GaebExportFormat;
import com.example.gaebviewer.application.gaeb.GaebExportService;
import com.example.gaebviewer.application.gaeb.GaebFormatConverter;
import com.example.gaebviewer.application.gaeb.GaebInfoTagReader;
import com.example.gaebviewer.application.gaeb.GaebPdfExportService;
import com.example.gaebviewer.application.gaeb.GaebSchemaVersion;
import com.example.gaebviewer.application.gaeb.PriceNumberParser;
import com.example.gaebviewer.domain.GaebPosition;
import com.example.gaebviewer.domain.GaebAreaData;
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
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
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
import com.vaadin.flow.data.renderer.ComponentRenderer;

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
    private final Button addAreaButton = new Button("Bereich anlegen");
    private final Button removeAreaDiscountButton = new Button("Bereichsnachlass entfernen");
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
    private boolean internalServiceChanged;

    private UUID currentDocumentId;
    private GaebEditorPositionEntity currentPosition;
    private GaebEditorPositionEntity lvRoot;
    private String currentFileName;
    private boolean currentDocumentEditable = true;
    private String exportError;
    private boolean suppressEditableChangeEvent = false;
    private final Map<String, TextField> metadataTagFields = new LinkedHashMap<>();
    private static final Map<String, LinkedHashMap<String, String>> AWARD_SIMPLE_FIELDS = Map.of(
            "OWN", linkedMetadataFields(
                    "DPNo", "DV-Nummer",
                    "AwardNo", "Vergabenummer",
                    "AcctRecNo", "Debitoren-Nummer",
                    "CntryType", "Art des Staates",
                    "CntryName", "Name des Staates (internationales Kfz-Kennzeichen)"),
            "Requester", linkedMetadataFields(
                    "RequestIDNo", "Identifizierungs-Nummer des Bedarfsträgers",
                    "RequestName", "Name des Bedarfsträgers"),
            "CTR", linkedMetadataFields(
                    "DPNo", "DV-Nummer",
                    "AwardNo", "Vergabenummer",
                    "AcctsPayNo", "Kreditoren-Nummer",
                    "BidderNo", "Bieternummer",
                    "CntryType", "Art des Staates",
                    "CntryName", "Name des Staates (internationales Kfz-Kennzeichen)",
                    "SectorType", "Branche",
                    "PrefBidType", "Bevorzugter Bewerber",
                    "SCType", "Art der Leistung"),
            "CnstSite", linkedMetadataFields(
                    "CnstSiteIDNo", "Identifizierungs-Nummer Ausführungsort",
                    "CnstSiteName", "Name Ausführungsort"),
            "NotifSite", linkedMetadataFields(
                    "NotifSiteIDNo", "Identifizierungs-Nummer Benachrichtigungsort",
                    "NotifSiteName", "Name Benachrichtigungsort"),
            "WgChange", linkedMetadataFields(
                    "LblRefWage", "Bezeichnung maßgebender Lohn",
                    "RedPriceComp", "Minderung der Preise in Prozent",
                    "RefBoQ", "Verweis auf das LV",
                    "RefLotNo", "Verweis auf Los",
                    "RefLotGrNo", "Verweis auf Losgruppe",
                    "RefItem", "Verweis auf Position",
                    "WgChangeRate", "Faktor der Lohnänderung"),
            "IndivAgrInfo", linkedMetadataFields(
                    "InfoPerson", "Auskunftserteilung durch",
                    "AttestPerson", "Bescheinigung von Stundenlohnzetteln durch"));

    public GaebEditorView(EditorApplicationService editorApplicationService,
                          GaebEditorSettingsService settingsService,
                          GaebMasterDataService masterDataService,
                          GaebExportService gaebExportService,
                          GaebFormatConverter gaebFormatConverter,
                          GaebPdfExportService gaebPdfExportService) {
        this.editorApplicationService = editorApplicationService;
        this.settingsService = settingsService;
        this.masterDataService = masterDataService;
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
        exportButton.addClickListener(event -> {
            if (exportError != null) {
                Notification.show(exportError);
            }
        });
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
                saveButton, addButton, addStageButton, addAreaButton, removeAreaDiscountButton,
                copyButton, moveUpButton, moveDownButton, deleteButton);
        saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        addButton.addThemeVariants(ButtonVariant.LUMO_SUCCESS);
        addStageButton.addThemeVariants(ButtonVariant.LUMO_SUCCESS);
        addAreaButton.addThemeVariants(ButtonVariant.LUMO_SUCCESS);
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
            if (!event.isFromClient()) {
                return;
            }
            if (selected != null) {
                try {
                    boolean inMaster = settingsService.loadInternalServices().stream()
                            .anyMatch(service -> service.getId().equals(selected.getId()));
                    if (!inMaster) {
                        internalServiceSelect.setValue(event.getOldValue());
                        Notification.show("Neue Zuordnungen sind nur aus dem Stamm-LV möglich.");
                        return;
                    }
                } catch (RuntimeException ex) {
                    internalServiceSelect.setValue(event.getOldValue());
                    Notification.show("Stamm-LV konnte nicht geladen werden: " + ex.getMessage());
                    return;
                }
            }
            internalServiceChanged = true;
            if (selected != null && selected.getUnitPrice() != null) {
                unitPriceField.setValue(selected.getUnitPrice().toPlainString());
            }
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
        positionGrid.addSelectionListener(event -> {
            GaebEditorPositionEntity selected = event.getFirstSelectedItem().orElse(null);
            showPositionDetails(selected == lvRoot ? null : selected);
        });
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
        addAreaButton.addClickListener(e -> openAddAreaDialog());
        removeAreaDiscountButton.addClickListener(e -> {
            if (currentPosition == null) {
                return;
            }
            UUID id = currentPosition.getId();
            try {
                editorApplicationService.removeAreaDiscount(currentDocumentId, id);
                reloadAndReselect(id);
                Notification.show("Bereichsnachlass entfernt.");
            } catch (Exception ex) {
                Notification.show("Nachlass konnte nicht entfernt werden: " + ex.getMessage());
            }
        });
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
            openEditMetadataDialog();
        } catch (Exception e) {
            setUiState("importError");
            Notification.show("Fehler beim Import: " + e.getMessage());
        }
    }

    private void openNewLvDialog() {
        setUiState("saving");
        try {
            List<NewLvOzLevelCommand> ozLevels = List.of(
                    new NewLvOzLevelCommand(1, OzFormattingService.defaultLevelLabel(1), 4, 1, "0"));
            NewLvCreationCommand command = new NewLvCreationCommand(
                    "", "", "1",
                    loadOptionValues(SettingOptionKey.NAME).stream().findFirst().orElse(null),
                    loadOptionValues(SettingOptionKey.LBL_BOQ).stream().findFirst().orElse(null),
                    null, null,
                    loadOptionValues(SettingOptionKey.CUR).stream().findFirst().orElse(null),
                    loadOptionValues(SettingOptionKey.CUR_LBL).stream().findFirst().orElse(null),
                    loadOptionValues(SettingOptionKey.CPV_CODE).stream().findFirst().orElse(null),
                    null, null, null, null, null, null, null,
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
            openEditMetadataDialog();
        } catch (Exception ex) {
            setUiState("validationError");
            Notification.show("Fehler beim Erstellen: " + ex.getMessage());
        }
    }

    private List<GaebInfoTagReader.InfoEntry> loadInfoEntries(UUID documentId) {
        try {
            byte[] current = editorApplicationService.loadDocument(documentId).orElseThrow().getHierarchyContent();
            return current == null || current.length == 0 ? List.of() : GaebInfoTagReader.read(current);
        } catch (Exception ex) {
            Notification.show("GAEB-Informationen konnten nicht geladen werden: " + ex.getMessage());
            return List.of();
        }
    }

    private Component createInfoSectionPanel(
            List<GaebInfoTagReader.InfoEntry> entries, String section) {
        List<GaebInfoTagReader.InfoEntry> sectionEntries = entries.stream()
                .filter(entry -> section.equals(entry.section()))
                .toList();
        return createInfoEntriesPanel(sectionEntries);
    }

    private Component createInfoSectionPanelForAwardTag(
            List<GaebInfoTagReader.InfoEntry> entries, String tagName) {
        List<GaebInfoTagReader.InfoEntry> awardEntries = entries.stream()
                .filter(entry -> "Vergabe".equals(entry.section()))
                .filter(entry -> entry.path().contains("/Award["))
                .filter(entry -> entry.path().contains("/" + tagName + "["))
                .toList();
        return createInfoEntriesPanel(awardEntries);
    }

    private Component createInfoEntriesPanel(List<GaebInfoTagReader.InfoEntry> sectionEntries) {
        if (sectionEntries.isEmpty()) {
            return new Span("Für diesen Bereich sind keine weiteren Informationen in der Datei vorhanden.");
        }

        Map<String, List<GaebInfoTagReader.InfoEntry>> groups = new LinkedHashMap<>();
        for (GaebInfoTagReader.InfoEntry entry : sectionEntries) {
            String label = entry.label();
            int separator = label.indexOf(" › ");
            String group = separator < 0 ? label : label.substring(0, separator);
            groups.computeIfAbsent(group, ignored -> new ArrayList<>()).add(entry);
        }

        Tabs subtabs = new Tabs();
        Div content = new Div();
        content.setWidthFull();
        Map<Tab, Component> panels = new LinkedHashMap<>();
        for (Map.Entry<String, List<GaebInfoTagReader.InfoEntry>> group : groups.entrySet()) {
            Tab tab = new Tab(group.getKey());
            Grid<GaebInfoTagReader.InfoEntry> grid = new Grid<>();
            grid.addColumn(entry -> formatLabelWithTag(entry.label(), extractTagFromPath(entry.path())))
                    .setHeader("Feld").setFlexGrow(1);
            grid.addColumn(new ComponentRenderer<>(entry -> {
                TextField value = metadataTagFields.get(entry.path());
                value.setWidthFull();
                value.setAriaLabel(formatLabelWithTag(entry.label(), extractTagFromPath(entry.path())));
                value.getStyle().set("background-color", "var(--lumo-success-color-10pct)");
                return value;
            })).setHeader("Wert").setFlexGrow(2);
            grid.setItems(group.getValue());
            grid.setAllRowsVisible(true);
            VerticalLayout panel = new VerticalLayout(grid);
            panel.setPadding(false);
            panel.setWidthFull();
            subtabs.add(tab);
            panels.put(tab, panel);
            content.add(panel);
        }
        subtabs.setSelectedTab(subtabs.getTabAt(0));
        panels.forEach((tab, panel) -> panel.setVisible(tab == subtabs.getSelectedTab()));
        subtabs.addSelectedChangeListener(event ->
                panels.forEach((tab, panel) -> panel.setVisible(tab == event.getSelectedTab())));
        VerticalLayout result = new VerticalLayout(subtabs, content);
        result.setPadding(false);
        result.setWidthFull();
        return result;
    }

    private Component createConfiguredAwardTagPanel(
            List<GaebInfoTagReader.InfoEntry> entries,
            String awardPath,
            String awardTag,
            LinkedHashMap<String, String> fieldLabels) {
        if (fieldLabels == null || fieldLabels.isEmpty()) {
            return createInfoSectionPanelForAwardTag(entries, awardTag);
        }
        Map<String, String> existingValuesByPath = new LinkedHashMap<>();
        for (GaebInfoTagReader.InfoEntry entry : entries) {
            if ("Vergabe".equals(entry.section())
                    && entry.path().contains("/Award[")
                    && entry.path().contains("/" + awardTag + "[")) {
                existingValuesByPath.put(entry.path(), entry.value());
            }
        }
        record FieldRow(String label, String path) { }
        List<FieldRow> rows = new ArrayList<>();
        for (Map.Entry<String, String> field : fieldLabels.entrySet()) {
            String path = awardPath + "/" + awardTag + "[1]/" + field.getKey() + "[1]";
            String value = existingValuesByPath.getOrDefault(path, "");
            String label = formatLabelWithTag(field.getValue(), field.getKey());
            ensureMetadataTagField(path, label, value);
            rows.add(new FieldRow(label, path));
        }
        Grid<FieldRow> grid = new Grid<>();
        grid.addColumn(FieldRow::label).setHeader("Feld").setFlexGrow(1);
        grid.addColumn(new ComponentRenderer<>(row -> {
            TextField value = metadataTagFields.get(row.path());
            value.setWidthFull();
            value.setAriaLabel(row.label());
            value.getStyle().set("background-color", "var(--lumo-success-color-10pct)");
            return value;
        })).setHeader("Wert").setFlexGrow(2);
        grid.setItems(rows);
        grid.setAllRowsVisible(true);
        VerticalLayout panel = new VerticalLayout(grid);
        panel.setPadding(false);
        panel.setWidthFull();
        return panel;
    }

    private void ensureMetadataTagField(String path, String ariaLabel, String value) {
        TextField field = metadataTagFields.get(path);
        if (field == null) {
            field = new TextField();
            field.setValue(value == null ? "" : value);
            metadataTagFields.put(path, field);
        } else if (field.getValue() == null || field.getValue().isBlank()) {
            field.setValue(value == null ? "" : value);
        }
        field.setAriaLabel(ariaLabel);
        field.setWidthFull();
    }

    private String formatLabelWithTag(String germanLabel, String tag) {
        String normalizedLabel = germanLabel == null ? "" : germanLabel.trim();
        String normalizedTag = tag == null ? "" : tag.trim();
        if (normalizedLabel.isBlank()) {
            return normalizedTag;
        }
        if (normalizedTag.isBlank()) {
            return normalizedLabel;
        }
        if (normalizedLabel.endsWith("(" + normalizedTag + ")")) {
            return normalizedLabel;
        }
        return normalizedLabel + " (" + normalizedTag + ")";
    }

    private String extractTagFromPath(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        int slash = path.lastIndexOf('/');
        if (slash < 0 || slash + 1 >= path.length()) {
            return path;
        }
        String segment = path.substring(slash + 1);
        int bracket = segment.indexOf('[');
        return bracket > 0 ? segment.substring(0, bracket) : segment;
    }

    private String resolveAwardPath(byte[] hierarchyContent) {
        List<GaebInfoTagReader.XmlRecord> awardContexts = GaebInfoTagReader.readContainerContexts(hierarchyContent, "Award");
        if (!awardContexts.isEmpty()) {
            return awardContexts.get(0).path();
        }
        String rootPath = "/GAEB[1]";
        try {
            List<GaebInfoTagReader.ProjectField> projectFields = GaebInfoTagReader.readProjectFields(hierarchyContent);
            if (!projectFields.isEmpty()) {
                String path = projectFields.get(0).path();
                int secondSlash = path.indexOf('/', 1);
                if (secondSlash > 0) {
                    rootPath = path.substring(0, secondSlash);
                }
            }
        } catch (Exception ignored) {
        }
        return rootPath + "/Award[1]";
    }

    private static LinkedHashMap<String, String> linkedMetadataFields(String... values) {
        LinkedHashMap<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put(values[i], values[i + 1]);
        }
        return result;
    }

    private Component createTabbedPanel(Map<String, Component> panelsByTitle) {
        Tabs tabs = new Tabs();
        Map<Tab, Component> tabPanels = new LinkedHashMap<>();
        Div content = new Div();
        content.setWidthFull();
        for (Map.Entry<String, Component> entry : panelsByTitle.entrySet()) {
            Tab tab = new Tab(entry.getKey());
            tabs.add(tab);
            tabPanels.put(tab, entry.getValue());
            content.add(entry.getValue());
        }
        tabs.setSelectedTab(tabs.getTabAt(0));
        tabPanels.forEach((tab, panel) -> panel.setVisible(tab == tabs.getSelectedTab()));
        tabs.addSelectedChangeListener(event ->
                tabPanels.forEach((tab, panel) -> panel.setVisible(tab == event.getSelectedTab())));
        VerticalLayout panel = new VerticalLayout(tabs, content);
        panel.setPadding(false);
        panel.setWidthFull();
        return panel;
    }

    private Component createProjectInfoPanel(List<GaebInfoTagReader.ProjectField> fields,
                                               Map<String, HasValue<?, String>> controls) {
        Map<String, Component> components = new LinkedHashMap<>();
        Map<String, String> labels = new LinkedHashMap<>();
        for (GaebInfoTagReader.ProjectField field : fields) {
            String baseLabel = field.description() == null || field.description().isBlank()
                    ? field.name()
                    : field.description();
            String label = formatLabelWithTag(baseLabel, field.name());
            Component component;
            if (field.structured()) {
                TextArea value = new TextArea();
                value.setValue(field.value());
                value.setReadOnly(true);
                value.setHelperText("Strukturierte XML-Daten (nur Anzeige)");
                component = value;
            } else if ("tgYesNo".equals(field.type()) || "tgYes".equals(field.type())) {
                RadioButtonGroup<String> value = new RadioButtonGroup<>();
                List<String> options = new ArrayList<>(List.of("Yes", "No"));
                if (!field.value().isBlank() && !options.contains(field.value())) {
                    options.add(field.value());
                }
                value.setItems(options);
                value.setItemLabelGenerator(option -> switch (option) {
                    case "Yes" -> "Ja";
                    case "No" -> "Nein";
                    default -> option;
                });
                if (!field.value().isBlank()) {
                    value.setValue(field.value());
                }
                if ("tgYes".equals(field.type())) {
                    value.setHelperText("Nein entfernt das optionale Tag; GAEB erlaubt hier nur Yes.");
                }
                controls.put(field.name(), value);
                component = value;
            } else if (!field.options().isEmpty()) {
                Select<String> value = selectWithExistingOption(null, field.options(), field.value());
                value.setEmptySelectionAllowed(true);
                controls.put(field.name(), value);
                component = value;
            } else {
                TextField value = new TextField();
                value.setValue(field.value());
                controls.put(field.name(), value);
                component = value;
            }
            component.getElement().setAttribute("aria-label", label);
            component.getElement().getStyle().set("width", "100%");
            components.put(field.name(), component);
            labels.put(field.name(), label);
        }
        Grid<GaebInfoTagReader.ProjectField> grid = new Grid<>();
        grid.addColumn(field -> labels.getOrDefault(field.name(), field.name()))
                .setHeader("Feldbezeichnung").setFlexGrow(2);
        grid.addColumn(new ComponentRenderer<>(field -> components.get(field.name())))
                .setHeader("Wert").setFlexGrow(3);
        grid.setItems(fields);
        grid.setAllRowsVisible(true);
        return grid;
    }

    private void openEditMetadataDialog() {
        if (currentDocumentId == null) {
            return;
        }
        metadataTagFields.clear();
        GaebDocumentEntity document = editorApplicationService.loadDocument(currentDocumentId).orElseThrow();
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("LV-Informationen bearbeiten");
        dialog.setWidth("1100px");
        dialog.setHeight("85vh");
        dialog.setResizable(true);
        dialog.setDraggable(true);

        TextField boqIdField = new TextField("LV-ID (BoQID)");
        boqIdField.setValue(nullToEmpty(document.getBoqId()));

        Select<String> nameSelect = selectWithExistingOption(
                "Name (Name)", loadOptionValues(SettingOptionKey.NAME), document.getNameValue());
        Select<String> lblBoqSelect = selectWithExistingOption(
                "Bezeichnung LV (LblBoQ)", loadOptionValues(SettingOptionKey.LBL_BOQ), document.getLblBoq());
        Select<String> curSelect = selectWithExistingOption(
                "Währung (Cur)", loadOptionValues(SettingOptionKey.CUR), document.getCur());
        Select<String> curLblSelect = selectWithExistingOption(
                "Währungsbezeichnung (CurLbl)", loadOptionValues(SettingOptionKey.CUR_LBL), document.getCurLbl());
        Select<String> cpvCodeSelect = selectWithExistingOption(
                "CPV-Code", loadOptionValues(SettingOptionKey.CPV_CODE), document.getCpvCode());
        Select<String> catSelect = selectWithExistingOption(
                "Kategorie (Cat)", loadOptionValues(SettingOptionKey.CAT), document.getCat());

        Select<NamedMasterData> ownerSelect = createMasterDataSelect("Auftraggeber (OWN)", masterDataService.loadOwners());
        ownerSelect.setValue(findMasterData(masterDataService.loadOwners(), document.getOwnerId()));
        Select<NamedMasterData> siteSelect = createMasterDataSelect("Ausführungsort (CnstSite)", masterDataService.loadConstructionSites());
        siteSelect.setValue(findMasterData(masterDataService.loadConstructionSites(), document.getCnstSiteId()));
        Select<NamedMasterData> requesterSelect = createMasterDataSelect("Bedarfsträger (Requester)", masterDataService.loadRequesters());
        requesterSelect.setValue(findMasterData(masterDataService.loadRequesters(), document.getRequesterId()));

        DatePicker bidDateField = new DatePicker("Angebotsdatum (BidDate)");
        bidDateField.setValue(document.getBidDate());
        DatePicker openDateField = new DatePicker("Eröffnungstermin (OpenDate)");
        openDateField.setValue(document.getOpenDate());
        TimePicker openTimeField = new TimePicker("Eröffnungszeit (OpenTime)");
        openTimeField.setValue(document.getOpenTime());
        DatePicker cnstStartField = new DatePicker("Ausführungsbeginn (CnstStart)");
        cnstStartField.setValue(document.getCnstStart());
        DatePicker cnstEndField = new DatePicker("Ausführungsende (CnstEnd)");
        cnstEndField.setValue(document.getCnstEnd());
        DatePicker evalEndField = new DatePicker("Bindefrist (EvalEnd)");
        evalEndField.setValue(document.getEvalEnd());

        TextField submLocField = new TextField("Angebotsabgabe (SubmLoc)");
        submLocField.setValue(nullToEmpty(document.getSubmLoc()));
        TextField warrDurField = new TextField("Gewährleistungsdauer (WarrDur)");
        warrDurField.setValue(nullToEmpty(document.getWarrDur()));
        TextField warrUnitField = new TextField("Einheit Gewährleistung (WarrUnit)");
        warrUnitField.setValue(nullToEmpty(document.getWarrUnit()));
        TextField contrNoField = new TextField("Vertragsnummer (ContrNo)");
        contrNoField.setValue(nullToEmpty(document.getContrNo()));
        DatePicker contrDateField = new DatePicker("Vertragsdatum (ContrDate)");
        contrDateField.setValue(document.getContrDate());

        List<GaebDocumentOzLevelEntity> savedLevels =
                editorApplicationService.loadOzLevels(currentDocumentId);

        FormLayout general = new FormLayout(
                boqIdField, nameSelect, lblBoqSelect,
                ownerSelect, siteSelect, requesterSelect, curSelect, curLblSelect, cpvCodeSelect
        );
        general.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 2));
        FormLayout dates = new FormLayout(
                bidDateField, openDateField, openTimeField, cnstStartField, cnstEndField, evalEndField);
        dates.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 3));
        FormLayout contract = new FormLayout(
                submLocField, warrDurField, warrUnitField, contrNoField, contrDateField, catSelect);
        contract.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 3));
        List<GaebInfoTagReader.InfoEntry> infoEntries = loadInfoEntries(currentDocumentId);
        infoEntries.stream().filter(entry -> !"Projektinformation".equals(entry.section()))
                .forEach(entry -> {
                    ensureMetadataTagField(
                            entry.path(),
                            formatLabelWithTag(entry.label(), extractTagFromPath(entry.path())),
                            entry.value());
                });
        List<GaebInfoTagReader.ProjectField> projectFields =
                GaebInfoTagReader.readProjectFields(document.getHierarchyContent());
        Map<String, HasValue<?, String>> projectControls = new LinkedHashMap<>();
        Component projectPanel = createProjectInfoPanel(projectFields, projectControls);
        Map<String, Component> awardPanels = new LinkedHashMap<>();
        String awardPath = resolveAwardPath(document.getHierarchyContent());
        awardPanels.put("GAEB-Datenaustauschphase (DP)", createInfoSectionPanelForAwardTag(infoEntries, "DP"));
        VerticalLayout awardInfoPanel = new VerticalLayout(
                general, dates, contract,
                createInfoSectionPanelForAwardTag(infoEntries, "AwardInfo"),
                new GaebMetadataRecordEditor(editorApplicationService, currentDocumentId));
        awardInfoPanel.setPadding(false);
        awardInfoPanel.setWidthFull();
        awardPanels.put("Vergabe (AwardInfo)", awardInfoPanel);
        awardPanels.put("Einzelauftrag (IndivAgrInfo)", createConfiguredAwardTagPanel(
                infoEntries, awardPath, "IndivAgrInfo", AWARD_SIMPLE_FIELDS.get("IndivAgrInfo")));
        awardPanels.put("Auftraggeber (OWN)", createConfiguredAwardTagPanel(
                infoEntries, awardPath, "OWN", AWARD_SIMPLE_FIELDS.get("OWN")));
        awardPanels.put("Bedarfsträger (Requester)", createConfiguredAwardTagPanel(
                infoEntries, awardPath, "Requester", AWARD_SIMPLE_FIELDS.get("Requester")));
        awardPanels.put("Bieter/Auftragnehmer (CTR)", createConfiguredAwardTagPanel(
                infoEntries, awardPath, "CTR", AWARD_SIMPLE_FIELDS.get("CTR")));
        awardPanels.put("Ausführungsort (CnstSite)", createConfiguredAwardTagPanel(
                infoEntries, awardPath, "CnstSite", AWARD_SIMPLE_FIELDS.get("CnstSite")));
        awardPanels.put("Benachrichtigungsort (NotifSite)", createConfiguredAwardTagPanel(
                infoEntries, awardPath, "NotifSite", AWARD_SIMPLE_FIELDS.get("NotifSite")));
        awardPanels.put("Zusatz (AddText)", createInfoSectionPanelForAwardTag(infoEntries, "AddText"));
        awardPanels.put("Lohnänderung (WgChange)", createConfiguredAwardTagPanel(
                infoEntries, awardPath, "WgChange", AWARD_SIMPLE_FIELDS.get("WgChange")));

        Map<String, Component> sectionPanels = new LinkedHashMap<>();
        sectionPanels.put("Projektinformation", projectPanel);
        sectionPanels.put("Vergabe", createTabbedPanel(awardPanels));
        sectionPanels.put("Rechnung", createInfoSectionPanel(infoEntries, "Rechnung"));
        sectionPanels.put("Bestellung", createInfoSectionPanel(infoEntries, "Bestellung"));
        sectionPanels.put("Zusatz", createInfoSectionPanel(infoEntries, "Zusätzliche Information"));
        VerticalLayout content = new VerticalLayout(createTabbedPanel(sectionPanels));
        content.setSizeFull();
        content.getStyle().set("overflow", "auto");

        Button save =  new Button("Änderungen speichern", e -> {
            try {
                List<NewLvOzLevelCommand> ozLevels = new ArrayList<>();
                if (savedLevels.isEmpty()) {
                    int levelCount = Math.max(1, document.getHierarchyLevelCount());
                    for (int level = 1; level <= levelCount; level++) {
                        ozLevels.add(new NewLvOzLevelCommand(level, OzFormattingService.defaultLevelLabel(level), 4, 1, "0"));
                    }
                } else {
                    for (GaebDocumentOzLevelEntity savedLevel : savedLevels) {
                        ozLevels.add(new NewLvOzLevelCommand(
                                savedLevel.getLevelNo(),
                                savedLevel.getLevelLabel(),
                                savedLevel.getDigits(),
                                savedLevel.getStep(),
                                savedLevel.getFillCharacter()));
                    }
                }
                NewLvCreationCommand command = new NewLvCreationCommand(
                        projectControls.get("NamePrj").getValue(), projectControls.get("LblPrj").getValue(), boqIdField.getValue(),
                        nameSelect.getValue(), lblBoqSelect.getValue(), selectedId(ownerSelect),
                        selectedId(siteSelect), curSelect.getValue(), curLblSelect.getValue(),
                        cpvCodeSelect.getValue(), bidDateField.getValue(), openDateField.getValue(),
                        openTimeField.getValue(), cnstStartField.getValue(), cnstEndField.getValue(),
                        evalEndField.getValue(), submLocField.getValue(), warrDurField.getValue(),
                        warrUnitField.getValue(), contrNoField.getValue(), contrDateField.getValue(),
                        selectedId(requesterSelect), catSelect.getValue(), ozLevels);
                Map<String, String> tagValues = new LinkedHashMap<>();
                metadataTagFields.forEach((path, field) -> tagValues.put(path, field.getValue()));
                for (GaebInfoTagReader.ProjectField field : projectFields) {
                    HasValue<?, String> control = projectControls.get(field.name());
                    if (control == null) {
                        continue;
                    }
                    String value = nullToEmpty(control.getValue());
                    if (!value.equals(field.value())) {
                        tagValues.put(field.path(), "tgYes".equals(field.type()) && "No".equals(value)
                                ? "" : value);
                    }
                }
                editorApplicationService.updateDocumentMetadata(currentDocumentId, command, tagValues);
                reloadPositions();
                Notification.show("LV-Informationen gespeichert.");
                dialog.close();
            } catch (Exception ex) {
                Notification.show("Fehler beim Speichern: " + ex.getMessage());
            }
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button toggleFullscreen = new Button("Vollbild");
        final boolean[] fullscreen = {false};
        toggleFullscreen.addClickListener(event -> {
            fullscreen[0] = !fullscreen[0];
            if (fullscreen[0]) {
                dialog.setWidth("100vw");
                dialog.setHeight("100vh");
                toggleFullscreen.setText("Vollbild beenden");
            } else {
                dialog.setWidth("1100px");
                dialog.setHeight("85vh");
                toggleFullscreen.setText("Vollbild");
            }
        });
        dialog.add(content);
        dialog.getFooter().add(new HorizontalLayout(toggleFullscreen, save, new Button("Abbrechen", e -> dialog.close())));
        dialog.open();
    }

    private void rebuildOzRows(List<OzLevelRow> rows, VerticalLayout layout, Integer levelCount) {
        int normalizedCount = levelCount == null ? 1 : Math.max(1, levelCount);
        rows.clear();
        layout.removeAll();
        for (int i = 1; i <= normalizedCount; i++) {
            TextField label = new TextField("Bezeichnung");
            label.setValue(OzFormattingService.defaultLevelLabel(i));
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
        if (label != null) {
            select.setLabel(label);
        }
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
        return PriceNumberParser.parse(value);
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
        updateExportAvailability();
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
        updateExportAvailability();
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

        GaebDocumentEntity document = editorApplicationService.loadDocument(currentDocumentId).orElseThrow();
        lvRoot = new GaebEditorPositionEntity(document.getId(), document, 0, "Leistungsverzeichnis",
                -1, "", document.getProjectName(), null, null, null, null, java.time.Instant.now());
        positionGrid.setItems(List.of(lvRoot), p -> p == lvRoot
                ? roots : childrenByParentNumber.getOrDefault(p.getPositionNumber(), List.of()));
        positionGrid.expand(lvRoot);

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
        unitPriceField.setValue(position.getUnitPrice() == null ? "" : position.getUnitPrice().toPlainString());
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
        List<GaebInternalServiceEntity> internalServices = new ArrayList<>(settingsService.loadInternalServices());
        internalServiceContainer.setVisible(true);
        currentSavedInternalServiceNumber = position.getInternalServiceNumber();
        GaebInternalServiceEntity mappedService = settingsService.findInternalService(position.getInternalServiceId());
        if (mappedService != null && internalServices.stream()
                .noneMatch(service -> service.getId().equals(mappedService.getId()))) {
            internalServices.add(mappedService);
        }
        internalServiceSelect.setItems(internalServices);
        internalServiceSelect.setValue(mappedService);
        internalServiceSelect.setHelperText(mappedService == null && currentSavedInternalServiceNumber != null
                ? "Bisherige Zuordnung: " + currentSavedInternalServiceNumber + " (nicht mehr vorhanden)"
                : null);
        internalServiceChanged = false;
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
        GaebAreaData selectedArea = currentPosition == null ? null : editorApplicationService.areaData(currentPosition);
        removeAreaDiscountButton.setEnabled(editableMode && selectedArea != null
                && selectedArea.discountPercent() != null);
        addButton.setEnabled(currentDocumentEditable && currentDocumentId != null);
        addStageButton.setEnabled(currentDocumentEditable && currentDocumentId != null);
        updateAreaAvailability();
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
                            currentDocumentEditable ? ordnungszahlField.getValue() : null,
                            currentDocumentEditable ? quantity.orElse(null) : null,
                            currentDocumentEditable ? unitField.getValue() : null,
                            currentDocumentEditable ? shortTextField.getValue() : null,
                            currentDocumentEditable ? longTextField.getValue() : null,
                            unitPrice.orElse(null),
                            textAdditionField.isVisible() ? textAdditionField.getValue() : null,
                            internalUnitSelect.getValue() == null ? null : internalUnitSelect.getValue().getUnit(),
                            true,
                            internalServiceSelect.getValue() == null
                                    ? null
                                    : internalServiceSelect.getValue().getServiceNumber(),
                            internalServiceChanged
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
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Position hinzufügen");

        VerticalLayout positionContent = new VerticalLayout();
        positionContent.setPadding(false);
        positionContent.setSpacing(true);
        List<GaebEditorPositionEntity> existingPositions = editorApplicationService.loadPositions(currentDocumentId);
        int boqIndex = currentPosition == null ? 0 : currentPosition.getBoqIndex();
        List<GaebEditorPositionEntity> availableStages = existingPositions.stream()
                .filter(GaebEditorPositionEntity::isHierarchyStage)
                .filter(position -> position.getBoqIndex() == boqIndex)
                .filter(position -> hierarchyDepth(position.getPositionNumber()) < ozLevels.size())
                .toList();
        Select<GaebEditorPositionEntity> parentStageSelect = new Select<>();
        parentStageSelect.setLabel("Übergeordnete Stufe");
        parentStageSelect.setEmptySelectionAllowed(true);
        parentStageSelect.setEmptySelectionCaption("Oberste Ebene");
        parentStageSelect.setItems(availableStages);
        parentStageSelect.setItemLabelGenerator(stage -> {
            if (stage == null) {
                return "Oberste Ebene";
            }
            int depth = Math.max(1, Math.min(ozLevels.size(), hierarchyDepth(stage.getPositionNumber())));
            String levelLabel = ozLevels.get(depth - 1).getLevelLabel();
            if (levelLabel == null || levelLabel.isBlank()) {
                levelLabel = "Stufe " + depth;
            }
            return levelLabel + " " + stage.getPositionNumber() + " - " + nullToEmpty(stage.getShortText());
        });
        parentStageSelect.setWidthFull();

        String defaultParentNumber = null;
        if (currentPosition != null) {
            defaultParentNumber = currentPosition.isHierarchyStage()
                    ? currentPosition.getPositionNumber()
                    : parentOz(currentPosition.getPositionNumber());
            while (defaultParentNumber != null) {
                String candidate = defaultParentNumber;
                GaebEditorPositionEntity matchingStage = availableStages.stream()
                        .filter(stage -> candidate.equals(stage.getPositionNumber()))
                        .findFirst()
                        .orElse(null);
                if (matchingStage != null) {
                    parentStageSelect.setValue(matchingStage);
                    break;
                }
                defaultParentNumber = parentOz(defaultParentNumber);
            }
        }

        TextField positionNumberField = new TextField("Positionsnummer (Item RNoPart)");
        positionNumberField.setRequiredIndicatorVisible(true);
        positionNumberField.setWidthFull();
        positionContent.add(parentStageSelect, positionNumberField);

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
            if (event.isFromClient() && selected != null && selected.getUnitPrice() != null) {
                priceField.setValue(selected.getUnitPrice().toPlainString());
            }
            if (selected != null && shortField.getValue().isBlank() && longField.getValue().isBlank()) {
                shortField.setValue(nullToEmpty(selected.getShortText()));
                longField.setValue(nullToEmpty(selected.getLongText()));
            }
        });
        positionContent.add(qtyField, unitFieldDialog, dialogUnitSelect, dialogServiceSelect,
                shortField, longField, priceField);

        Span target = new Span();
        parentStageSelect.addValueChangeListener(event -> {
            updateNextPositionNumber(parentStageSelect, positionNumberField);
            target.setText(positionParentDescription(parentStageSelect.getValue()));
        });
        updateNextPositionNumber(parentStageSelect, positionNumberField);
        target.setText(positionParentDescription(parentStageSelect.getValue()));

        Button create = new Button("Hinzufügen", event -> createPositionFromDialog(dialog, parentStageSelect,
                positionNumberField, qtyField, unitFieldDialog, shortField, longField, priceField,
                dialogUnitSelect, dialogServiceSelect));
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancel = new Button("Abbrechen", e -> dialog.close());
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
        UUID documentId = currentDocumentId;
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Stufen verwalten");
        dialog.setWidth("700px");
        VerticalLayout levelsLayout = new VerticalLayout();
        levelsLayout.setPadding(false);
        Runnable refresh = () -> {
            levelsLayout.removeAll();
            try {
                List<GaebHierarchyLevel> levels = editorApplicationService.loadHierarchyLevels(documentId);
                updateAreaAvailability();
                if (levels.isEmpty()) {
                    levelsLayout.add(new Span("Noch keine Stufen vorhanden."));
                }
                for (GaebHierarchyLevel level : levels) {
                    Span description = new Span("Stufe " + level.levelNo() + ": "
                            + (level.label().isBlank() ? "(ohne Bezeichnung)" : level.label())
                            + " · " + level.length() + " Stellen · "
                            + (level.numeric() ? "numerisch" : "alphanumerisch"));
                    Button edit = new Button("Bearbeiten",
                            event -> openHierarchyLevelEditor(documentId, level, refreshLevels(dialog)));
                    Button delete = new Button("Löschen", event -> {
                        Dialog confirm = new Dialog();
                        confirm.setHeaderTitle("Stufe löschen");
                        confirm.add(new Span("Soll Stufe " + level.levelNo() + " wirklich gelöscht werden?"));
                        Button confirmDelete = new Button("Löschen", e -> {
                            try {
                                editorApplicationService.deleteHierarchyLevel(documentId, level.levelNo());
                                updateAreaAvailability();
                                confirm.close();
                                dialog.close();
                                openAddStageDialog();
                                setUiState("saved");
                                Notification.show("Stufe gelöscht.");
                            } catch (Exception ex) {
                                setUiState("validationError");
                                Notification.show("Fehler beim Löschen der Stufe: " + ex.getMessage());
                            }
                        });
                        confirmDelete.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_PRIMARY);
                        confirm.getFooter().add(confirmDelete, new Button("Abbrechen", e -> confirm.close()));
                        confirm.open();
                    });
                    HorizontalLayout row = new HorizontalLayout(description, edit, delete);
                    row.setWidthFull();
                    row.setAlignItems(Alignment.CENTER);
                    row.expand(description);
                    levelsLayout.add(row);
                }
            } catch (Exception ex) {
                levelsLayout.add(new Span("Stufen konnten nicht geladen werden: " + ex.getMessage()));
            }
        };
        refresh.run();
        Button create = new Button("Neue Stufe anlegen",
                event -> openHierarchyLevelEditor(documentId, null, refresh));
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.add(levelsLayout, create);
        dialog.getFooter().add(new Button("Schließen", e -> dialog.close()));
        dialog.open();
    }

    private void updateAreaAvailability() {
        if (!currentDocumentEditable || currentDocumentId == null) {
            addAreaButton.setEnabled(false);
            return;
        }
        try {
            addAreaButton.setEnabled(!editorApplicationService.loadHierarchyLevels(currentDocumentId).isEmpty());
        } catch (Exception ex) {
            addAreaButton.setEnabled(false);
            Notification.show("Stufen konnten nicht geladen werden: " + ex.getMessage());
        }
    }

    private void openAddAreaDialog() {
        if (currentDocumentId == null || !currentDocumentEditable) {
            return;
        }
        GaebEditorPositionEntity selected = positionGrid.asSingleSelect().getValue();
        if (selected == null) {
            Notification.show("Bitte das Haupt-LV oder einen Bereich auswählen.");
            return;
        }
        UUID documentId = currentDocumentId;
        GaebEditorPositionEntity parent = selected == lvRoot ? null : selected;
        if (parent != null && !parent.isHierarchyStage()) {
            String number = parent.getPositionNumber();
            int dot = number == null ? -1 : number.lastIndexOf('.');
            String parentNumber = dot < 0 ? null : number.substring(0, dot);
            int boqIndex = parent.getBoqIndex();
            parent = editorApplicationService.loadPositions(documentId).stream()
                    .filter(item -> item.isHierarchyStage() && item.getBoqIndex() == boqIndex
                            && java.util.Objects.equals(item.getPositionNumber(), parentNumber))
                    .findFirst().orElse(null);
            if (parent == null) {
                Notification.show("Für einen Bereich auf der ersten Stufe bitte das Haupt-LV auswählen.");
                return;
            }
        }
        final GaebEditorPositionEntity targetParent = parent;
        int depth = parent == null ? 1 : hierarchyDepth(parent.getPositionNumber()) + 1;
        GaebHierarchyLevel level;
        try {
            level = editorApplicationService.loadHierarchyLevels(documentId).stream()
                    .filter(item -> item.levelNo() == depth).findFirst().orElse(null);
        } catch (Exception ex) {
            Notification.show("Stufen konnten nicht geladen werden: " + ex.getMessage());
            return;
        }
        if (level == null) {
            Notification.show("Für diese Hierarchiestufe muss zuerst eine Stufe angelegt werden.");
            return;
        }
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Bereich anlegen – Stufe " + depth);
        dialog.setWidth("600px");
        TextField number = new TextField("Ordnungszahl");
        number.setMaxLength(level.length());
        number.setHelperText(level.numeric() ? "Numerisch; führende Nullen sind nicht relevant."
                : "Alphanumerisch; alle Stellen sind relevant.");
        TextArea label = new TextArea("Bezeichnung");
        label.setWidthFull();
        label.setMaxLength(100000);
        Checkbox changeOrder = new Checkbox("Nachtrag");
        IntegerField changeNumber = new IntegerField("Nachtragsnummer");
        changeNumber.setMin(1);
        changeNumber.setMax(999);
        Select<String> status = new Select<>();
        Map<String, String> statuses = new LinkedHashMap<>();
        statuses.put("Recog", "Erkannt");
        statuses.put("Filed", "Angemeldet");
        statuses.put("Offered", "Angeboten");
        statuses.put("Withdrawn", "Zurückgezogen");
        statuses.put("Rejected", "Abgelehnt");
        statuses.put("ObjToRecj", "Widerspruch zur Ablehnung");
        statuses.put("FormAckn", "Sachlich anerkannt");
        statuses.put("Approved", "Genehmigt");
        status.setLabel("Nachtragsstatus");
        status.setItems(statuses.keySet());
        status.setItemLabelGenerator(statuses::get);
        changeNumber.setVisible(false);
        status.setVisible(false);
        changeOrder.addValueChangeListener(e -> {
            changeNumber.setVisible(e.getValue());
            status.setVisible(e.getValue());
        });
        Checkbox alternative = new Checkbox("Alternativbereich");
        IntegerField group = new IntegerField("Grundnummer");
        group.setMin(0);
        group.setMax(999);
        Select<Integer> existingGroup = new Select<>();
        existingGroup.setLabel("Vorhandene Grundnummer");
        existingGroup.setEmptySelectionAllowed(true);
        Select<Integer> serial = new Select<>();
        serial.setLabel("Verfügbare Seriennummer");
        Select<Boolean> accepted = new Select<>();
        accepted.setLabel("Beauftragt");
        accepted.setItems(true, false);
        accepted.setItemLabelGenerator(value -> value ? "Ja" : "Nein");
        Map<Integer, java.util.Set<Integer>> used;
        try {
            used = editorApplicationService.usedAlternativeNumbers(documentId);
        } catch (Exception ex) {
            Notification.show("Alternativnummern konnten nicht geladen werden: " + ex.getMessage());
            return;
        }
        group.setHelperText("Vorhandene Grundnummern: "
                + (used.isEmpty() ? "keine" : used.keySet().toString()));
        existingGroup.setItems(used.keySet().stream().sorted().toList());
        existingGroup.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                group.setValue(e.getValue());
            }
        });
        Runnable updateSerial = () -> {
            Integer value = group.getValue();
            serial.clear();
            serial.setItems(value == null ? List.of() : java.util.stream.IntStream.rangeClosed(0, 9)
                    .filter(n -> !used.getOrDefault(value, java.util.Set.of()).contains(n))
                    .boxed().toList());
        };
        group.addValueChangeListener(e -> updateSerial.run());
        group.setVisible(false);
        existingGroup.setVisible(false);
        serial.setVisible(false);
        accepted.setVisible(false);
        alternative.addValueChangeListener(e -> {
            group.setVisible(e.getValue());
            existingGroup.setVisible(e.getValue() && !used.isEmpty());
            serial.setVisible(e.getValue());
            accepted.setVisible(e.getValue());
        });
        Checkbox discount = new Checkbox("Nachlass auf den Bereich");
        TextField discountPercent = new TextField("Nachlass in %");
        discountPercent.setHelperText("Die unterstützten GAEB-Formate erlauben keinen Bereichsnachlass; "
                + "der XML-Export wird deshalb gesperrt.");
        discountPercent.setVisible(false);
        discount.addValueChangeListener(e -> discountPercent.setVisible(e.getValue()));
        Button create = new Button("Anlegen", event -> {
            if (number.isEmpty() || label.getValue().isBlank()) {
                Notification.show("Bitte Ordnungszahl und Bezeichnung eingeben.");
                return;
            }
            if (changeOrder.getValue() && (changeNumber.getValue() == null || status.getValue() == null)) {
                Notification.show("Bitte Nachtragsnummer und Status angeben.");
                return;
            }
            if (alternative.getValue() && (group.getValue() == null
                    || serial.getValue() == null || accepted.getValue() == null)) {
                Notification.show("Bitte Grundnummer, Seriennummer und Beauftragung angeben.");
                return;
            }
            BigDecimal percent = null;
            if (discount.getValue()) {
                percent = PriceNumberParser.parse(discountPercent.getValue()).orElse(null);
                if (percent == null) {
                    Notification.show("Bitte einen gültigen Nachlass eingeben.");
                    return;
                }
            }
            GaebAreaData data = new GaebAreaData(changeOrder.getValue() ? changeNumber.getValue() : 0,
                    changeOrder.getValue() ? status.getValue() : null,
                    alternative.getValue() ? group.getValue() : null,
                    alternative.getValue() ? serial.getValue() : null,
                    alternative.getValue() ? accepted.getValue() : null, percent);
            try {
                GaebEditorPositionEntity created = editorApplicationService.createArea(documentId,
                        targetParent == null ? null : targetParent.getId(),
                        new AreaCreateCommand(number.getValue(), label.getValue(), data));
                dialog.close();
                if (targetParent != null) {
                    expandedPositionNumbers.add(targetParent.getPositionNumber());
                }
                reloadAndReselect(created.getId());
                updateExportAvailability();
                setUiState("saved");
                Notification.show("Bereich angelegt.");
            } catch (Exception ex) {
                setUiState("validationError");
                Notification.show("Fehler beim Anlegen des Bereichs: " + ex.getMessage());
            }
        });
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        VerticalLayout content = new VerticalLayout(number, label, changeOrder, changeNumber, status,
                alternative, existingGroup, group, serial, accepted, discount, discountPercent);
        content.setPadding(false);
        dialog.add(content);
        dialog.getFooter().add(create, new Button("Abbrechen", e -> dialog.close()));
        dialog.open();
    }

    private Runnable refreshLevels(Dialog dialog) {
        return () -> {
            dialog.close();
            openAddStageDialog();
        };
    }

    private void openHierarchyLevelEditor(UUID documentId, GaebHierarchyLevel level, Runnable refresh) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(level == null ? "Stufe anlegen" : "Stufe bearbeiten");
        dialog.setWidth("520px");

        TextField labelField = new TextField("Stufenbezeichnung");
        labelField.setMaxLength(40);
        labelField.setRequiredIndicatorVisible(true);
        labelField.setWidthFull();
        IntegerField digitsField = new IntegerField("Stellenanzahl der Ordnungszahl");
        digitsField.setMin(1);
        digitsField.setMax(14);
        digitsField.setValue(2);
        digitsField.setRequiredIndicatorVisible(true);

        Select<Boolean> numericSelect = new Select<>();
        numericSelect.setLabel("Art der Ordnungszahl");
        numericSelect.setItems(true, false);
        numericSelect.setItemLabelGenerator(value -> value ? "Numerisch" : "Alphanumerisch");
        numericSelect.setRequiredIndicatorVisible(true);
        numericSelect.setHelperText("Bei numerischen Ordnungszahlen sind führende Nullen nicht relevant.");
        numericSelect.setWidthFull();
        if (level != null) {
            labelField.setValue(level.label());
            digitsField.setValue(level.length());
            numericSelect.setValue(level.numeric());
        }

        Button create = new Button(level == null ? "Anlegen" : "Speichern", event -> {
            String label = labelField.getValue();
            if (label.isBlank() || label.length() > 40) {
                labelField.setInvalid(true);
                labelField.setErrorMessage("Bitte eine Stufenbezeichnung mit höchstens 40 Zeichen eingeben.");
                return;
            }
            Integer digits = digitsField.getValue();
            if (digits == null || digits < 1 || digits > 14) {
                digitsField.setInvalid(true);
                digitsField.setErrorMessage("Bitte eine Stellenanzahl zwischen 1 und 14 eingeben.");
                return;
            }
            Boolean numeric = numericSelect.getValue();
            if (numeric == null) {
                numericSelect.setInvalid(true);
                numericSelect.setErrorMessage("Bitte die Art der Ordnungszahl auswählen.");
                return;
            }
            numericSelect.setInvalid(false);
            setUiState("saving");
            try {
                if (level == null) {
                    editorApplicationService.addOzLevel(documentId, label, digits, 1, "0", numeric);
                } else {
                    editorApplicationService.updateHierarchyLevel(documentId, level.levelNo(), label, digits, numeric);
                }
                dialog.close();
                refresh.run();
                setUiState("saved");
                Notification.show(level == null ? "Stufe angelegt." : "Stufe gespeichert.");
            } catch (Exception ex) {
                setUiState("validationError");
                Notification.show("Fehler beim Speichern der Stufe: " + ex.getMessage());
            }
        });
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        VerticalLayout content = new VerticalLayout(labelField, digitsField, numericSelect);
        content.setPadding(false);
        dialog.add(content);
        dialog.getFooter().add(new HorizontalLayout(create, new Button("Abbrechen", e -> dialog.close())));
        dialog.open();
    }

    private void updateNextPositionNumber(
            Select<GaebEditorPositionEntity> parentStageSelect, TextField positionNumberField) {
        GaebEditorPositionEntity parentStage = parentStageSelect.getValue();
        String parentNumber = parentStage == null ? null : parentStage.getPositionNumber();
        int positionLevel = hierarchyDepth(parentNumber) + 1;
        int boqIndex = parentStage != null
                ? parentStage.getBoqIndex()
                : currentPosition == null ? 0 : currentPosition.getBoqIndex();
        try {
            String nextNumber = editorApplicationService.generateNextOz(
                    currentDocumentId, parentNumber, positionLevel, 1, boqIndex);
            int lastSeparator = nextNumber.lastIndexOf('.');
            positionNumberField.setValue(nextNumber.substring(lastSeparator + 1));
        } catch (Exception ex) {
            positionNumberField.clear();
            Notification.show("Fehler bei der nächsten Positionsnummer: " + ex.getMessage());
        }
    }

    private void createPositionFromDialog(
            Dialog dialog,
            Select<GaebEditorPositionEntity> parentStageSelect,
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
        if (positionNumber.contains(".")) {
            positionNumberField.setInvalid(true);
            positionNumberField.setErrorMessage("Bitte nur eine Positionsnummer ohne Punkt eingeben.");
            return;
        }
        positionNumberField.setInvalid(false);
        GaebEditorPositionEntity parentStage = parentStageSelect.getValue();
        String parentNumber = parentStage == null ? "" : nullToEmpty(parentStage.getPositionNumber()).trim();
        String fullPositionNumber = parentNumber.isEmpty()
                ? positionNumber
                : parentNumber + "." + positionNumber;
        UUID referencePositionId = parentStage != null
                ? parentStage.getId()
                : currentPosition == null ? null : currentPosition.getId();
        setUiState("saving");
        try {
            if (serviceSelect.getValue() != null && settingsService.loadInternalServices().stream()
                    .noneMatch(service -> service.getId().equals(serviceSelect.getValue().getId()))) {
                throw new IllegalArgumentException("Neue Zuordnungen sind nur aus dem Stamm-LV möglich.");
            }
            GaebEditorPositionEntity created = editorApplicationService.createPosition(
                    currentDocumentId,
                    referencePositionId,
                    new PositionCreateCommand(
                            fullPositionNumber,
                            PriceNumberParser.parse(qtyField.getValue()).orElse(null),
                            unitField.getValue(),
                            shortField.getValue(),
                            longField.getValue(),
                            parseUnitPrice(priceField.getValue()).orElse(null),
                            null));
            dialog.close();
            if (unitSelect.getValue() != null || serviceSelect.getValue() != null) {
                editorApplicationService.updatePosition(currentDocumentId, created.getId(),
                        new PositionUpdateCommand(null, null, null, null, null,
                                parseUnitPrice(priceField.getValue()).orElse(null), null,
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

    private String positionParentDescription(GaebEditorPositionEntity parentStage) {
        if (parentStage == null) {
            return "Wird angelegt unter: Oberste Ebene";
        }
        return "Wird angelegt unter: Stufe " + parentStage.getPositionNumber()
                + " - " + nullToEmpty(parentStage.getShortText());
    }

    private static int hierarchyDepth(String positionNumber) {
        if (positionNumber == null || positionNumber.isBlank()) {
            return 0;
        }
        return positionNumber.split("\\.").length;
    }

    private static String parentOz(String positionNumber) {
        if (positionNumber == null) {
            return null;
        }
        int separator = positionNumber.lastIndexOf('.');
        return separator < 0 ? null : positionNumber.substring(0, separator);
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
        exportError = null;
        if (format != GaebExportFormat.PDF) {
            try {
                List<GaebPosition> exportPositions = editorApplicationService.loadPositions(documentId).stream()
                        .map(this::toExportGaebPosition).toList();
                gaebExportService.validateAreaExport(exportPositions, format.getGaebVersion());
                byte[] candidate = gaebExportService.exportCurrentState(
                        document.getHierarchyContent(), exportPositions);
                gaebExportService.validateSchema(
                        gaebFormatConverter.convert(candidate, format.getGaebVersion()),
                        format.getGaebVersion());
            } catch (IllegalArgumentException ex) {
                exportError = ex.getMessage();
                exportAnchor.getElement().removeAttribute("href");
                exportButton.setEnabled(true);
                return;
            }
        }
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
            gaebExportService.validateAreaExport(exportPositions, format.getGaebVersion());
            byte[] updatedXml = gaebExportService.exportCurrentState(
                    editorApplicationService.loadDocument(documentId).orElseThrow().getHierarchyContent(), exportPositions);
            byte[] converted = gaebFormatConverter.convert(updatedXml, format.getGaebVersion());
            gaebExportService.validateSchema(converted, format.getGaebVersion());
            return new ByteArrayInputStream(converted);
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
        position.setAreaData(editorApplicationService.areaData(entity));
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

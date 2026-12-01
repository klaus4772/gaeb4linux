package com.example.gaebviewer.ui;

import com.example.gaebviewer.application.editor.GaebEditorSettingsService;
import com.example.gaebviewer.application.gaeb.PriceNumberParser;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalBoqEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalServiceEntity;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.component.upload.receivers.MemoryBuffer;

import java.math.BigDecimal;
import java.util.UUID;

public class InternalBoqSettings extends VerticalLayout {
    private final GaebEditorSettingsService service;
    private final Grid<GaebInternalBoqEntity> boqs = new Grid<>();
    private final Grid<GaebInternalServiceEntity> items = new Grid<>();
    private GaebInternalBoqEntity selectedBoq;
    private GaebInternalServiceEntity selectedItem;
    private final Button rename = new Button("LV umbenennen");
    private final Button deleteBoq = new Button("LV löschen");
    private final Button setMaster = new Button("Als Stamm-LV festlegen");
    private final Button addItem = new Button("Position hinzufügen");
    private final Button editItem = new Button("Position bearbeiten");
    private final Button deleteItem = new Button("Position löschen");
    private final Upload upload;
    private UUID uploadBoqId;

    public InternalBoqSettings(GaebEditorSettingsService service) {
        this.service = service;
        setPadding(false);
        setWidthFull();
        boqs.addColumn(GaebInternalBoqEntity::getName).setHeader("Internes LV").setAutoWidth(true);
        boqs.addColumn(boq -> boq.isMaster() ? "Ja" : "").setHeader("Stamm-LV").setAutoWidth(true);
        boqs.setHeight("200px");
        boqs.addSelectionListener(event -> {
            selectedBoq = event.getFirstSelectedItem().orElse(null);
            reloadItems();
        });
        items.addColumn(GaebInternalServiceEntity::getServiceNumber).setHeader("Leistungsnummer").setAutoWidth(true);
        items.addColumn(GaebInternalServiceEntity::getShortText).setHeader("Kurztext").setFlexGrow(1);
        items.addColumn(GaebInternalServiceEntity::getLongText).setHeader("Langtext").setFlexGrow(1);
        items.addColumn(GaebInternalServiceEntity::getUnit).setHeader("Einheit").setAutoWidth(true);
        items.addColumn(item -> number(item.getQuantity())).setHeader("Menge").setAutoWidth(true);
        items.addColumn(item -> number(item.getUnitPrice())).setHeader("EP").setAutoWidth(true);
        items.setHeight("300px");
        items.addSelectionListener(event -> {
            selectedItem = event.getFirstSelectedItem().orElse(null);
            updateButtons();
        });
        Button createBoq = new Button("Internes LV anlegen", event -> editBoq(null));
        rename.addClickListener(event -> editBoq(selectedBoq));
        deleteBoq.addClickListener(event -> confirmDelete("Internes LV und alle seine Positionen löschen?",
                () -> { service.deleteInternalBoq(selectedBoq.getId()); reloadBoqs(null); }));
        setMaster.addClickListener(event -> {
            try {
                UUID id = selectedBoq.getId();
                service.setMasterInternalBoq(id);
                reloadBoqs(id);
            } catch (RuntimeException ex) { error(ex); }
        });
        addItem.addClickListener(event -> editItem(null));
        editItem.addClickListener(event -> editItem(selectedItem));
        deleteItem.addClickListener(event -> confirmDelete("Position löschen?", () -> {
            service.deleteInternalService(selectedItem.getId());
            reloadItems();
        }));
        MemoryBuffer buffer = new MemoryBuffer();
        upload = new Upload(buffer);
        upload.setUploadButton(new Button("GAEB-XML-Positionen importieren"));
        upload.setMaxFiles(1);
        upload.setMaxFileSize(20 * 1024 * 1024);
        upload.addStartedListener(event -> uploadBoqId = selectedBoq == null ? null : selectedBoq.getId());
        upload.addSucceededListener(event -> {
            try (var input = buffer.getInputStream()) {
                if (uploadBoqId == null) throw new IllegalStateException("Bitte zuerst ein internes LV auswählen.");
                int count = service.importInternalBoqItems(uploadBoqId, input);
                reloadItems();
                Notification.show(count + " Positionen importiert.");
            } catch (Exception ex) {
                error(ex);
            } finally {
                upload.clearFileList();
            }
        });
        upload.addFileRejectedListener(event -> Notification.show("Datei abgelehnt: " + event.getErrorMessage()));
        upload.addFailedListener(event -> Notification.show("Import fehlgeschlagen: " + event.getReason().getMessage()));
        add(new H2("Interne Leistungsverzeichnisse"), boqs,
                new HorizontalLayout(createBoq, rename, deleteBoq, setMaster),
                new Span("Positionen des ausgewählten internen LV"), items,
                new HorizontalLayout(addItem, editItem, deleteItem), upload);
        reloadBoqs(null);
    }

    private void reloadBoqs(UUID selectId) {
        var all = service.loadInternalBoqs();
        boqs.setItems(all);
        selectedBoq = null;
        if (selectId != null) {
            all.stream().filter(boq -> boq.getId().equals(selectId)).findFirst().ifPresent(boqs::select);
        }
        reloadItems();
    }

    private void reloadItems() {
        selectedItem = null;
        items.setItems(selectedBoq == null ? java.util.List.of() : service.loadInternalServices(selectedBoq.getId()));
        updateButtons();
    }

    private void updateButtons() {
        boolean hasBoq = selectedBoq != null;
        rename.setEnabled(hasBoq);
        deleteBoq.setEnabled(hasBoq);
        setMaster.setEnabled(hasBoq && !selectedBoq.isMaster());
        addItem.setEnabled(hasBoq);
        upload.setVisible(hasBoq);
        editItem.setEnabled(hasBoq && selectedItem != null);
        deleteItem.setEnabled(hasBoq && selectedItem != null);
    }

    private void editBoq(GaebInternalBoqEntity boq) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(boq == null ? "Internes LV anlegen" : "Internes LV umbenennen");
        TextField name = new TextField("Bezeichnung");
        name.setMaxLength(255);
        if (boq != null) name.setValue(boq.getName());
        dialog.add(name);
        dialog.getFooter().add(new Button("Speichern", event -> {
            try {
                UUID id;
                if (boq == null) id = service.addInternalBoq(name.getValue()).getId();
                else {
                    id = boq.getId();
                    service.renameInternalBoq(id, name.getValue());
                }
                dialog.close();
                reloadBoqs(id);
            } catch (RuntimeException ex) { error(ex); }
        }), new Button("Abbrechen", event -> dialog.close()));
        dialog.open();
    }

    private void editItem(GaebInternalServiceEntity item) {
        UUID boqId = selectedBoq.getId();
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(item == null ? "Interne Position anlegen" : "Interne Position bearbeiten");
        dialog.setWidth("700px");
        TextField number = new TextField("Interne Leistungsnummer");
        number.setMaxLength(50);
        number.setHelperText(item == null
                ? "Leer lassen für automatische Vergabe; Nummern sind LV-übergreifend eindeutig."
                : "Nummern sind LV-übergreifend eindeutig.");
        TextArea shortText = new TextArea("Kurztext");
        TextArea longText = new TextArea("Langtext");
        shortText.setWidthFull();
        longText.setWidthFull();
        TextField unit = new TextField("Einheit");
        unit.setMaxLength(20);
        TextField quantity = new TextField("Menge");
        TextField price = new TextField("EP");
        if (item != null) {
            number.setValue(item.getServiceNumber());
            shortText.setValue(item.getShortText());
            longText.setValue(item.getLongText());
            unit.setValue(item.getUnit() == null ? "" : item.getUnit());
            quantity.setValue(number(item.getQuantity()));
            price.setValue(number(item.getUnitPrice()));
        }
        dialog.add(new VerticalLayout(number, shortText, longText, new HorizontalLayout(unit, quantity, price)));
        dialog.getFooter().add(new Button("Speichern", event -> {
            try {
                BigDecimal qty = parseNumber(quantity.getValue(), "Menge");
                BigDecimal ep = parseNumber(price.getValue(), "EP");
                if (item == null) service.addInternalService(boqId, number.getValue(), shortText.getValue(),
                        longText.getValue(), unit.getValue(), qty, ep);
                else service.updateInternalService(item.getId(), number.getValue(), shortText.getValue(),
                        longText.getValue(), unit.getValue(), qty, ep);
                dialog.close();
                reloadItems();
            } catch (RuntimeException ex) { error(ex); }
        }), new Button("Abbrechen", event -> dialog.close()));
        dialog.open();
    }

    private void confirmDelete(String message, Runnable delete) {
        Dialog dialog = new Dialog();
        dialog.add(new Span(message));
        Button confirm = new Button("Löschen", event -> {
            try { delete.run(); dialog.close(); } catch (RuntimeException ex) { error(ex); }
        });
        confirm.addThemeVariants(ButtonVariant.LUMO_ERROR);
        dialog.getFooter().add(confirm, new Button("Abbrechen", event -> dialog.close()));
        dialog.open();
    }

    private static BigDecimal parseNumber(String value, String field) {
        if (value == null || value.isBlank()) return null;
        return PriceNumberParser.parse(value)
                .orElseThrow(() -> new IllegalArgumentException("Ungültige Zahl für " + field + "."));
    }

    private static String number(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    private static void error(Exception ex) {
        Throwable cause = ex;
        while (cause.getCause() != null) cause = cause.getCause();
        Notification.show("Fehler: " + cause.getMessage());
    }
}

package com.example.gaebviewer.ui;

import com.example.gaebviewer.application.editor.EditorApplicationService;
import com.example.gaebviewer.application.gaeb.GaebInfoTagReader;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

final class GaebMetadataRecordEditor extends VerticalLayout {

    private static final Map<String, String> CO_STATUS = Map.of(
            "Recog", "Erkannt", "Filed", "Angemeldet", "Offered", "Angeboten",
            "Withdrawn", "Zurückgezogen", "Rejected", "Abgelehnt", "ObjToRecj", "Widerspruch zur Ablehnung",
            "FormAckn", "Sachlich anerkannt", "Approved", "Genehmigt");
    private static final Map<String, String> CO_PHASE = Map.of(
            "CallChangOrder", "Nachtrag angefordert",
            "SupplBid", "Nachtragsangebot",
            "SupplAgree", "Nachtragsvereinbarung");
    private static final Map<String, String> CO_INIT = Map.of(
            "Owner", "Auftraggeber", "Contractor", "Auftragnehmer");
    private static final Map<String, String> DAYS_TYPE = Map.of(
            "work days", "Werktage", "week days", "Wochentage", "calendar days", "Kalendertage");

    private final EditorApplicationService service;
    private final UUID documentId;

    GaebMetadataRecordEditor(EditorApplicationService service, UUID documentId) {
        this.service = service;
        this.documentId = documentId;
        setPadding(false);
        setSpacing(true);
        refresh();
    }

    private void refresh() {
        removeAll();
        add(new H4("Nachträge"));
        List<GaebInfoTagReader.XmlRecord> awardContexts = loadContexts("AwardInfo");
        if (awardContexts.isEmpty()) {
            add(new Span("Im GAEB-Dokument ist noch kein AwardInfo-Bereich vorhanden."));
            add(new Button("AwardInfo-Bereich anlegen", event -> {
                service.createMetadataRecord(documentId, ensureAwardPath(), "AwardInfo", Map.of());
                refresh();
            }));
        } else {
            for (GaebInfoTagReader.XmlRecord context : awardContexts) {
                add(createRecordsPanel("Nachträge", "COInfo", context.path(),
                        record -> record.values().getOrDefault("CONo", ""),
                        linkedFields("COPhase", "Datenaustauschphase",
                                "COStatus", "Status", "COInit", "Ersteller",
                                "COReas", "Begründung", "RefBoQCOInfo", "Bezeichnung Auftrags-LV",
                                "CODate", "Beauftragungsdatum"),
                        List.of("CONo"), Map.of("COPhase", CO_PHASE, "COStatus", CO_STATUS, "COInit", CO_INIT),
                        "Nachtrag", 999));
                add(cashDiscountPanel(context.path()));
            }
        }

        add(new H4("Berufsgenossenschaft"));
        List<GaebInfoTagReader.XmlRecord> contractorContexts = loadContexts("CTR");
        if (contractorContexts.isEmpty()) {
            add(new Span("Im GAEB-Dokument ist noch kein Bereich für Bieter/Auftragnehmer (CTR) vorhanden."));
            add(new Button("CTR-Bereich anlegen", event -> {
                service.createMetadataRecord(documentId, ensureAwardPath(), "CTR", Map.of());
                refresh();
            }));
        } else {
            for (GaebInfoTagReader.XmlRecord context : contractorContexts) {
                add(createRecordsPanel("Berufsgenossenschaft", "InsAs", context.path(),
                        record -> record.values().getOrDefault("InsAsName", ""),
                        linkedFields("InsAsName", "Bezeichnung der BG",
                                "InsAsDate", "Mitglied seit", "InsAsNo", "Mitgliedsnummer"),
                        List.of("InsAsName", "InsAsDate", "InsAsNo"), Map.of(),
                        "Berufsgenossenschaft", 1));
                if (loadRecords("InsAs").stream()
                        .anyMatch(record -> context.path().equals(record.parentPath()))) {
                    add(new Span("Das GAEB-Schema erlaubt unter CTR genau einen InsAs-Datensatz."));
                }
            }
        }

        add(new H4("Adressen"));
        for (String parentName : List.of("OWN", "Requester", "CTR", "CnstSite", "NotifSite")) {
            List<GaebInfoTagReader.XmlRecord> parents = loadContexts(parentName);
            if (parents.isEmpty()) {
                VerticalLayout panel = new VerticalLayout();
                panel.setPadding(false);
                panel.add(new H4(parentDisplayName(parentName)));
                panel.add(new Span("Noch kein Bereich vorhanden."));
                panel.add(new Button(parentDisplayName(parentName) + " anlegen", event -> {
                    service.createMetadataRecord(documentId, ensureAwardPath(), parentName, Map.of());
                    refresh();
                }));
                add(panel);
            } else {
                for (int i = 0; i < parents.size(); i++) {
                    GaebInfoTagReader.XmlRecord parent = parents.get(i);
                    String label = parentDisplayName(parentName) + (parents.size() > 1 ? " " + (i + 1) : "");
                    add(createAddressPanel(label, parent.path()));
                }
            }
        }
    }

    private Component createAddressPanel(String label, String parentPath) {
        VerticalLayout panel = new VerticalLayout();
        panel.setPadding(false);
        panel.add(new H4(label));
        List<GaebInfoTagReader.XmlRecord> addresses = loadRecords("Address").stream()
                .filter(record -> parentPath.equals(record.parentPath()))
                .toList();
        if (addresses.isEmpty()) {
            Button addAddress = new Button("Adresse anlegen", event -> openConfiguredRecordDialog(
                    "Adresse", "Address", parentPath, null,
                    linkedFields("Name1", "Name Zeile 1", "Name2", "Name Zeile 2",
                            "Name3", "Name Zeile 3", "Name4", "Name Zeile 4",
                            "Street", "Straße und Hausnummer", "PCode", "Postleitzahl",
                            "City", "Ort", "Country", "Land", "ILN", "Internationale Lokationsnummer",
                            "Contact", "Ansprechpartner",
                            "Phone", "Telefon", "Fax", "Fax", "Email", "E-Mail", "VATID", "USt-ID"),
                    List.of("Name1", "Street", "PCode", "City"), Map.of(), this::refresh));
            panel.add(addAddress);
        } else {
            for (GaebInfoTagReader.XmlRecord address : addresses) {
                panel.add(createRecordsPanel("Adresse", "Address", parentPath,
                        record -> record.values().getOrDefault("Name1", ""),
                        linkedFields("Name1", "Name Zeile 1", "Name2", "Name Zeile 2",
                                "Name3", "Name Zeile 3", "Name4", "Name Zeile 4",
                                "Street", "Straße und Hausnummer", "PCode", "Postleitzahl",
                                "City", "Ort", "Country", "Land", "ILN", "Internationale Lokationsnummer",
                                "Contact", "Ansprechpartner",
                                "Phone", "Telefon", "Fax", "Fax", "Email", "E-Mail", "VATID", "USt-ID"),
                        List.of("Name1", "Street", "PCode", "City"), Map.of(), "Adresse", 1));
                panel.add(createRecordsPanel("Bankverbindungen", "Bank", address.path(),
                        record -> record.values().getOrDefault("LblBank", ""),
                        linkedFields("LblBank", "Geldinstitut", "BRNo", "Bankleitzahl",
                                "AcctNo", "Kontonummer", "BIC", "BIC", "IBAN", "IBAN"),
                        List.of("LblBank", "BRNo", "AcctNo"), Map.of(), "Bankverbindung", 0));
                boolean hasIln = address.values().containsKey("ILN")
                        && !address.values().get("ILN").isBlank();
                boolean hasCatalogAssignments = loadRecords("CtlgAssign").stream()
                        .anyMatch(record -> address.path().equals(record.parentPath()));
                if (!hasIln || hasCatalogAssignments) {
                    panel.add(createRecordsPanel("Katalogzuordnungen", "CtlgAssign", address.path(),
                        record -> record.values().getOrDefault("CtlgID", ""),
                            linkedFields("CtlgID", "Katalogidentifikator",
                                    "CtlgCode", "Zuordnungsschlüssel", "Quantity", "Anteil"),
                            List.of("CtlgID", "CtlgCode"), Map.of(), "Katalogzuordnung", 0));
                } else {
                    panel.add(new Span("Die Adresse enthält eine ILN; Katalogzuordnungen sind daher nicht verfügbar."));
                }
            }
        }
        return panel;
    }

    private Component cashDiscountPanel(String parentPath) {
        VerticalLayout panel = new VerticalLayout();
        panel.setPadding(false);
        panel.add(new H4("Skonto"));
        List<GaebInfoTagReader.XmlRecord> records = loadRecords("CashDiscount").stream()
                .filter(record -> parentPath.equals(record.parentPath()))
                .toList();
        Grid<GaebInfoTagReader.XmlRecord> grid = new Grid<>();
        grid.addColumn(record -> cashDiscountSummary(record.values())).setHeader("Zahlungsziel und Skonto");
        grid.setItems(records);
        grid.setSelectionMode(Grid.SelectionMode.SINGLE);
        grid.setAllRowsVisible(true);
        panel.add(grid);
        Button add = new Button("Skonto gewähren", event ->
                openCashDiscountDialog(parentPath, null, this::refresh));
        add.setEnabled(records.size() < 3);
        Button edit = new Button("Bearbeiten", event -> {
            GaebInfoTagReader.XmlRecord selected = grid.asSingleSelect().getValue();
            if (selected != null) {
                openCashDiscountDialog(parentPath, selected, this::refresh);
            }
        });
        Button delete = new Button("Löschen", event -> {
            GaebInfoTagReader.XmlRecord selected = grid.asSingleSelect().getValue();
            if (selected != null) {
                service.deleteMetadataRecord(documentId, selected.path());
                refresh();
            }
        });
        edit.setEnabled(false);
        delete.setEnabled(false);
        grid.asSingleSelect().addValueChangeListener(event -> {
            boolean hasSelection = event.getValue() != null;
            edit.setEnabled(hasSelection);
            delete.setEnabled(hasSelection);
        });
        panel.add(new HorizontalLayout(add, edit, delete));
        return panel;
    }

    private String cashDiscountSummary(Map<String, String> values) {
        String target;
        if (values.containsKey("CashDiscDate")) {
            target = "Zahlungsziel: " + values.get("CashDiscDate");
        } else {
            String type = values.get("CashDiscDays@TypeOfDays");
            target = values.getOrDefault("CashDiscDays@Days", "") + " Tage ("
                    + (type == null ? "Tageart fehlt" : DAYS_TYPE.getOrDefault(type, type)) + ")";
        }
        return target + ", Skonto: " + values.getOrDefault("DiscountPcnt", "") + " %";
    }

    private Component createRecordsPanel(
            String title,
            String elementName,
            String parentPath,
            java.util.function.Function<GaebInfoTagReader.XmlRecord, String> summary,
            LinkedHashMap<String, String> fields,
            List<String> required,
            Map<String, Map<String, String>> enums,
            String recordLabel,
            int schemaMaximum) {
        VerticalLayout panel = new VerticalLayout();
        panel.setPadding(false);
        panel.add(new H4(title));
        List<GaebInfoTagReader.XmlRecord> records = loadRecords(elementName).stream()
                .filter(record -> parentPath.equals(record.parentPath()))
                .toList();
        Grid<GaebInfoTagReader.XmlRecord> grid = new Grid<>();
        grid.addColumn(summary::apply).setHeader("Einträge");
        grid.setItems(records);
        grid.setSelectionMode(Grid.SelectionMode.SINGLE);
        grid.setAllRowsVisible(true);
        panel.add(grid);
        Button add = new Button(recordLabel + " anlegen", event -> openConfiguredRecordDialog(
                recordLabel, elementName, parentPath, null, fields, required, enums, this::refresh));
        int nextNo = nextChangeOrderNumber(records);
        boolean addressHasIln = "CtlgAssign".equals(elementName)
                && loadRecords("Address").stream()
                .filter(address -> parentPath.equals(address.path()))
                .anyMatch(address -> !address.values().getOrDefault("ILN", "").isBlank());
        add.setEnabled((schemaMaximum == 0 || records.size() < schemaMaximum)
                && (!"COInfo".equals(elementName) || nextNo <= 999)
                && !addressHasIln);
        Button edit = new Button("Bearbeiten", event -> {
            GaebInfoTagReader.XmlRecord selected = grid.asSingleSelect().getValue();
            if (selected != null) {
                openConfiguredRecordDialog(recordLabel, elementName, parentPath, selected,
                        fields, required, enums, this::refresh);
            }
        });
        Button delete = new Button("Löschen", event -> {
            GaebInfoTagReader.XmlRecord selected = grid.asSingleSelect().getValue();
            if (selected != null) {
                service.deleteMetadataRecord(documentId, selected.path());
                refresh();
            }
        });
        edit.setEnabled(false);
        delete.setEnabled(false);
        grid.asSingleSelect().addValueChangeListener(event -> {
            boolean hasSelection = event.getValue() != null;
            edit.setEnabled(hasSelection);
            delete.setEnabled(hasSelection);
        });
        panel.add(new HorizontalLayout(add, edit, delete));
        return panel;
    }

    private void openConfiguredRecordDialog(
            String recordLabel, String elementName, String parentPath, GaebInfoTagReader.XmlRecord record,
            LinkedHashMap<String, String> fields, List<String> required,
            Map<String, Map<String, String>> enums, Runnable afterSave) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle((record == null ? "Anlegen: " : "Bearbeiten: ") + recordLabel);
        VerticalLayout form = new VerticalLayout();
        form.setPadding(false);
        Map<String, Component> controls = new LinkedHashMap<>();
        Map<String, String> values = record == null ? Map.of() : record.values();

        if ("COInfo".equals(elementName)) {
            List<GaebInfoTagReader.XmlRecord> scopedRecords = loadRecords("COInfo")
                    .stream().filter(item -> parentPath.equals(item.parentPath())).toList();
            int nextNumber = nextChangeOrderNumber(scopedRecords);
            TextField number = new TextField("Nachtragsnummer");
            number.setReadOnly(true);
            number.setValue(record == null ? Integer.toString(nextNumber)
                    : values.getOrDefault("CONo", Integer.toString(nextNumber)));
            controls.put("CONo", number);
            form.add(number);
        }

        for (Map.Entry<String, String> field : fields.entrySet()) {
            String key = field.getKey();
            Component control;
            if (enums.containsKey(key)) {
                Select<String> select = new Select<>();
                select.setLabel(field.getValue());
                select.setEmptySelectionAllowed(!required.contains(key));
                Map<String, String> options = enums.get(key);
                select.setItems(options.keySet());
                select.setItemLabelGenerator(value -> value == null ? "" : options.getOrDefault(value, value));
                String current = values.get(key);
                if (current != null) {
                    select.setValue(current);
                }
                control = select;
            } else if (key.endsWith("Date")) {
                DatePicker datePicker = new DatePicker(field.getValue());
                String current = values.get(key);
                if (current != null && !current.isBlank()) {
                    datePicker.setValue(LocalDate.parse(current));
                }
                control = datePicker;
            } else {
                TextField text = new TextField(field.getValue());
                text.setValue(values.getOrDefault(key, ""));
                text.setWidthFull();
                control = text;
            }
            controls.put(key, control);
            form.add(control);
        }

        Button save = new Button("Speichern", event -> {
            Map<String, String> updated = new LinkedHashMap<>();
            for (Map.Entry<String, Component> entry : controls.entrySet()) {
                String value = controlValue(entry.getValue());
                boolean missingRequired = required.contains(entry.getKey()) && value.isBlank();
                ((com.vaadin.flow.component.HasValidation) entry.getValue()).setInvalid(missingRequired);
                if (missingRequired) {
                    return;
                }
                updated.put(entry.getKey(), value);
            }
            if ("Address".equals(elementName) && record != null
                    && !updated.getOrDefault("ILN", "").isBlank()
                    && !Objects.equals(record.values().getOrDefault("ILN", ""), updated.get("ILN"))
                    && loadRecords("CtlgAssign").stream()
                    .anyMatch(item -> record.path().equals(item.parentPath()))) {
                TextField iln = (TextField) controls.get("ILN");
                iln.setInvalid(true);
                iln.setErrorMessage("Eine Adresse darf nicht gleichzeitig ILN und Katalogzuordnung enthalten.");
                return;
            }
            if (record == null && "COInfo".equals(elementName)
                    && Integer.parseInt(updated.get("CONo")) > 999) {
                return;
            }
            if (record == null) {
                service.createMetadataRecord(documentId, parentPath, elementName, updated);
            } else {
                service.updateMetadataRecord(documentId, record.path(), updated);
            }
            dialog.close();
            afterSave.run();
        });
        dialog.add(form);
        dialog.getFooter().add(new HorizontalLayout(save, new Button("Abbrechen", event -> dialog.close())));
        dialog.open();
    }

    private void openCashDiscountDialog(
            String parentPath, GaebInfoTagReader.XmlRecord record, Runnable afterSave) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(record == null ? "Skonto gewähren" : "Skonto bearbeiten");
        Select<String> targetType = new Select<>();
        targetType.setLabel("Zahlungsziel");
        targetType.setItems("Tage", "Datum");
        targetType.setValue(record != null && record.values().containsKey("CashDiscDate") ? "Datum" : "Tage");
        IntegerField days = new IntegerField("Zahlungsfrist in Tagen (CashDiscDays@Days)");
        days.setMin(1);
        Select<String> daysType = new Select<>();
        daysType.setLabel("Tageart (CashDiscDays@TypeOfDays)");
        daysType.setItems(DAYS_TYPE.keySet());
        daysType.setItemLabelGenerator(value -> value == null ? "" : DAYS_TYPE.getOrDefault(value, value));
        daysType.setValue(record == null ? "calendar days"
                : record.values().getOrDefault("CashDiscDays@TypeOfDays", "calendar days"));
        DatePicker date = new DatePicker("Zahlungsziel (CashDiscDate)");
        TextField percent = new TextField("Skonto in Prozent (DiscountPcnt)");
        percent.setValue(record == null ? "" : record.values().getOrDefault("DiscountPcnt", ""));
        if (record != null) {
            String count = record.values().get("CashDiscDays@Days");
            if (count != null && count.matches("\\d+")) {
                days.setValue(Integer.parseInt(count));
            }
            String dateValue = record.values().get("CashDiscDate");
            if (dateValue != null && !dateValue.isBlank()) {
                date.setValue(LocalDate.parse(dateValue));
            }
        }
        targetType.addValueChangeListener(event -> {
            boolean useDays = "Tage".equals(event.getValue());
            days.setVisible(useDays);
            daysType.setVisible(useDays);
            date.setVisible(!useDays);
        });
        boolean useDaysInitially = "Tage".equals(targetType.getValue());
        days.setVisible(useDaysInitially);
        daysType.setVisible(useDaysInitially);
        date.setVisible(!useDaysInitially);
        VerticalLayout form = new VerticalLayout(targetType, days, daysType, date, percent);
        form.setPadding(false);
        Button save = new Button("Speichern", event -> {
            String percentage = percent.getValue().trim().replace(',', '.');
            if (percent.getValue().isBlank() || ("Tage".equals(targetType.getValue())
                    ? days.getValue() == null || days.getValue() < 1
                    : date.getValue() == null) || daysType.getValue() == null) {
                return;
            }
            try {
                BigDecimal discount = new BigDecimal(percentage);
                if (discount.signum() < 0 || discount.precision() > 9 || discount.scale() > 6) {
                    percent.setInvalid(true);
                    percent.setErrorMessage("Maximal 9 Stellen insgesamt, davon höchstens 6 Nachkommastellen.");
                    return;
                }
            } catch (NumberFormatException ex) {
                percent.setInvalid(true);
                percent.setErrorMessage("Bitte einen gültigen Prozentwert eingeben.");
                return;
            }
            Map<String, String> values = new LinkedHashMap<>();
            if ("Tage".equals(targetType.getValue())) {
                values.put("CashDiscDays", "");
                values.put("CashDiscDays@Days", days.getValue().toString());
                values.put("CashDiscDays@TypeOfDays", daysType.getValue());
            } else {
                values.put("CashDiscDate", date.getValue().toString());
            }
            values.put("DiscountPcnt", percentage);
            if (record == null) {
                service.createMetadataRecord(documentId, parentPath, "CashDiscount", values);
            } else {
                service.updateMetadataRecord(documentId, record.path(), values);
            }
            dialog.close();
            afterSave.run();
        });
        dialog.add(form);
        dialog.getFooter().add(new HorizontalLayout(save, new Button("Abbrechen", event -> dialog.close())));
        dialog.open();
    }

    private String controlValue(Component component) {
        if (component instanceof TextField field) {
            return field.getValue().trim();
        }
        if (component instanceof Select<?> select) {
            Object value = select.getValue();
            return value == null ? "" : value.toString();
        }
        if (component instanceof DatePicker datePicker) {
            return datePicker.getValue() == null ? "" : datePicker.getValue().toString();
        }
        return "";
    }

    private LinkedHashMap<String, String> linkedFields(String... values) {
        LinkedHashMap<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put(values[i], values[i + 1] + " (" + values[i] + ")");
        }
        return result;
    }

    private int nextChangeOrderNumber(List<GaebInfoTagReader.XmlRecord> records) {
        BigInteger next = records.stream()
                .map(item -> item.values().get("CONo"))
                .filter(value -> value != null && value.matches("\\d+"))
                .map(BigInteger::new)
                .max(BigInteger::compareTo)
                .orElse(BigInteger.ZERO)
                .add(BigInteger.ONE);
        return next.min(BigInteger.valueOf(1000)).intValue();
    }

    private List<GaebInfoTagReader.XmlRecord> loadContexts(String elementName) {
        List<GaebInfoTagReader.XmlRecord> contexts = service.loadMetadataContexts(documentId, elementName);
        return contexts == null ? List.of() : contexts;
    }

    private List<GaebInfoTagReader.XmlRecord> loadRecords(String elementName) {
        List<GaebInfoTagReader.XmlRecord> records = service.loadMetadataRecords(documentId, elementName);
        return records == null ? List.of() : records;
    }

    private String ensureAwardPath() {
        List<GaebInfoTagReader.XmlRecord> award = loadContexts("Award");
        if (!award.isEmpty()) {
            return award.get(0).path();
        }
        String rootPath = resolveRootPath();
        service.createMetadataRecord(documentId, rootPath, "Award", Map.of());
        List<GaebInfoTagReader.XmlRecord> created = loadContexts("Award");
        if (created.isEmpty()) {
            throw new IllegalStateException("Award-Bereich konnte nicht angelegt werden.");
        }
        return created.get(0).path();
    }

    private String resolveRootPath() {
        for (String rootCandidate : List.of("GAEBInfo", "PrjInfo", "Award")) {
            List<GaebInfoTagReader.XmlRecord> contexts = loadContexts(rootCandidate);
            if (!contexts.isEmpty()) {
                String path = contexts.get(0).path();
                int secondSlash = path.indexOf('/', 1);
                if (secondSlash > 0) {
                    return path.substring(0, secondSlash);
                }
            }
        }
        return "/GAEB[1]";
    }

    private String parentDisplayName(String parentName) {
        return switch (parentName) {
            case "OWN" -> "Auftraggeber";
            case "Requester" -> "Bedarfsträger";
            case "CTR" -> "Bieter/Auftragnehmer";
            case "CnstSite" -> "Ausführungsort";
            case "NotifSite" -> "Benachrichtigungsort";
            default -> parentName;
        };
    }
}

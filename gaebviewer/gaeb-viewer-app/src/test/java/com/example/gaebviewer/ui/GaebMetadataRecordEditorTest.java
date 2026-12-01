package com.example.gaebviewer.ui;

import com.example.gaebviewer.application.editor.EditorApplicationService;
import com.example.gaebviewer.application.gaeb.GaebInfoTagReader;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GaebMetadataRecordEditorTest {
    private static final String AWARD_INFO = "/GAEB[1]/Award[1]/AwardInfo[1]";

    @AfterEach
    void clearCurrentUi() {
        UI.setCurrent(null);
    }

    @Test
    void opensChangeOrderDialogWithOptionalSelects() {
        UI ui = new UI();
        UI.setCurrent(ui);
        EditorApplicationService service = mock(EditorApplicationService.class);
        UUID id = UUID.randomUUID();
        when(service.loadMetadataContexts(id, "AwardInfo")).thenReturn(List.of(
                new GaebInfoTagReader.XmlRecord(AWARD_INFO, "/GAEB[1]/Award[1]", Map.of())));
        GaebMetadataRecordEditor editor = new GaebMetadataRecordEditor(service, id);
        ui.add(editor);

        assertDoesNotThrow(() -> button(editor, "Nachtrag anlegen").click());
    }

    @Test
    void displaysDiscountWithMissingDayType() {
        UI ui = new UI();
        UI.setCurrent(ui);
        EditorApplicationService service = mock(EditorApplicationService.class);
        UUID id = UUID.randomUUID();
        when(service.loadMetadataContexts(id, "AwardInfo")).thenReturn(List.of(
                new GaebInfoTagReader.XmlRecord(AWARD_INFO, "/GAEB[1]/Award[1]", Map.of())));
        when(service.loadMetadataRecords(id, "CashDiscount")).thenReturn(List.of(
                new GaebInfoTagReader.XmlRecord(AWARD_INFO + "/CashDiscount[1]", AWARD_INFO,
                        Map.of("CashDiscDays@Days", "14", "DiscountPcnt", "2"))));
        GaebMetadataRecordEditor editor = new GaebMetadataRecordEditor(service, id);
        ui.add(editor);

        assertDoesNotThrow(() -> button(editor, "Skonto gewähren").click());
    }

    private static Button button(Component component, String text) {
        return descendants(component).filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }

    private static Stream<Component> descendants(Component component) {
        return Stream.concat(Stream.of(component), component.getChildren().flatMap(
                GaebMetadataRecordEditorTest::descendants));
    }
}

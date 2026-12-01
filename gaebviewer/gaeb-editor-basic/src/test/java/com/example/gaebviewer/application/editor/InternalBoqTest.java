package com.example.gaebviewer.application.editor;

import com.example.gaebviewer.EditorTestApplication;
import com.example.gaebviewer.domain.GaebBoQ;
import com.example.gaebviewer.domain.GaebPosition;
import com.example.gaebviewer.domain.GaebProject;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebEditorPositionRepository;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalServiceEntity;
import com.example.gaebviewer.infrastructure.editor.persistence.GaebInternalServiceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(classes = EditorTestApplication.class)
@Transactional
class InternalBoqTest {
    @Autowired GaebEditorSettingsService settings;
    @Autowired GaebEditorPersistenceService persistence;
    @Autowired EditorApplicationService editor;
    @Autowired GaebInternalServiceRepository services;
    @Autowired GaebEditorPositionRepository positions;
    @Autowired EntityManager entityManager;

    @Test
    void managesSeveralBoqsAndImportsOnlyItems() {
        UUID first = settings.addInternalBoq("Erstes LV").getId();
        UUID second = settings.addInternalBoq("Zweites LV").getId();
        settings.setMasterInternalBoq(first);
        settings.addInternalService(first, null, "Manuell", "Text", "m", null, new BigDecimal("4.125"));
        String xml = """
                <GAEB xmlns="http://www.gaeb.de/GAEB_DA_XML/DA81/3.3"><BoQ><BoQBody>
                  <BoQCtgy RNoPart="1"><LblTx><p><span>Kein Item</span></p></LblTx><BoQBody><Itemlist>
                    <Item RNoPart="01"><Qty>2.125</Qty><QU>m2</QU>
                      <Description><CompleteText><DetailTxt><Text><p><span>Lang</span><br/><span>Text</span></p></Text></DetailTxt>
                      <OutlineText><OutlTxt><TextOutlTxt><p><span>Kurz</span></p></TextOutlTxt></OutlTxt></OutlineText>
                      </CompleteText></Description><UP>12.345</UP></Item>
                    <Item RNoPart="02"><Qty>1</Qty><QU>St</QU></Item>
                  </Itemlist></BoQBody></BoQCtgy>
                </BoQBody></BoQ></GAEB>
                """;
        assertThat(settings.importInternalBoqItems(second, stream(xml))).isEqualTo(2);
        var imported = settings.loadInternalServices(second);
        assertThat(imported).extracting(GaebInternalServiceEntity::getServiceNumber).containsExactly("2", "3");
        assertThat(imported.get(0).getShortText()).isEqualTo("Kurz");
        assertThat(imported.get(0).getLongText()).isEqualTo("Lang\nText");
        assertThat(imported.get(0).getUnit()).isEqualTo("m2");
        assertThat(imported.get(0).getQuantity()).isEqualByComparingTo("2.125");
        assertThat(imported.get(0).getUnitPrice()).isEqualByComparingTo("12.345");
        assertThat(imported.get(1).getUnitPrice()).isNull();
        assertThat(settings.loadInternalServices()).hasSize(1);
        settings.setMasterInternalBoq(second);
        assertThat(settings.loadInternalServices()).hasSize(2);
        settings.updateInternalService(imported.get(0).getId(), "A-10", "Neu", "Geändert",
                "m", new BigDecimal("3"), new BigDecimal("9.125"));
        settings.deleteInternalService(imported.get(1).getId());
        settings.addInternalService(second, null, "Zusätzlich", "", "St", null, null);
        assertThat(settings.loadInternalServices(second)).hasSize(2);
        settings.renameInternalBoq(second, "Umbenannt");
        settings.deleteInternalBoq(second);
        assertThat(settings.loadInternalServices()).isEmpty();
        assertThat(settings.loadInternalBoqs()).extracting("name").containsExactly("Erstes LV");
    }

    @Test
    void assignmentKeepsItsSnapshotWhenMasterChangesOrServiceIsDeleted() {
        UUID first = settings.addInternalBoq("A").getId();
        UUID second = settings.addInternalBoq("B").getId();
        var assigned = settings.addInternalService(first, "X", "Kurz", "Lang", "m",
                null, new BigDecimal("12.345"));
        settings.setMasterInternalBoq(first);
        GaebProject project = new GaebProject();
        GaebBoQ boq = new GaebBoQ();
        GaebPosition item = new GaebPosition();
        item.setNumber("1");
        boq.addPosition(item);
        project.addBoQ(boq);
        UUID documentId = persistence.importDocument("<GAEB/>".getBytes(StandardCharsets.UTF_8), "a.x81", project).getId();
        UUID positionId = persistence.loadPositions(documentId).get(0).getId();
        editor.updatePosition(documentId, positionId, new PositionUpdateCommand(
                null, null, null, null, null, null, null, null, false, "X", true));
        settings.setMasterInternalBoq(second);
        settings.deleteInternalService(assigned.getId());
        entityManager.flush();
        entityManager.clear();
        var position = persistence.loadPosition(positionId).orElseThrow();
        assertThat(position.getInternalServiceNumber()).isEqualTo("X");
        assertThat(position.getInternalServiceId()).isEqualTo(assigned.getId());
        assertThat(position.getUnitPrice()).isEqualByComparingTo("12.345");
    }

    @Test
    void migratesExistingServicesAndPositionReferencesToDefaultMaster() {
        var legacy = services.save(new GaebInternalServiceEntity(UUID.randomUUID(), "OLD", "Kurz", "Lang"));
        GaebProject project = new GaebProject();
        GaebBoQ boq = new GaebBoQ();
        GaebPosition item = new GaebPosition();
        item.setNumber("1");
        boq.addPosition(item);
        project.addBoQ(boq);
        UUID documentId = persistence.importDocument("<GAEB/>".getBytes(StandardCharsets.UTF_8), "a.x81", project).getId();
        var position = persistence.loadPositions(documentId).get(0);
        position.setInternalServiceNumber("OLD");
        positions.saveAndFlush(position);
        assertThat(settings.loadInternalServices()).extracting(GaebInternalServiceEntity::getId).contains(legacy.getId());
        assertThat(settings.loadInternalBoqs()).filteredOn("master", true).hasSize(1);
        assertThat(position.getInternalServiceId()).isEqualTo(legacy.getId());
    }

    @Test
    void rejectsMalformedNumbersDuringImport() {
        UUID id = settings.addInternalBoq("Test").getId();
        assertThatThrownBy(() -> settings.importInternalBoqItems(id,
                stream("<GAEB><Item RNoPart=\"1\"><UP>kaputt</UP></Item></GAEB>")))
                .hasRootCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void assigningServiceWithoutPriceKeepsExistingPrice() {
        UUID boqId = settings.addInternalBoq("A").getId();
        settings.setMasterInternalBoq(boqId);
        settings.addInternalService(boqId, "A1", "Kurz", "Lang", "m", null, null);
        GaebProject project = new GaebProject();
        GaebBoQ boq = new GaebBoQ();
        GaebPosition item = new GaebPosition();
        item.setNumber("1");
        item.setUnitPrice(new BigDecimal("7.50"));
        boq.addPosition(item);
        project.addBoQ(boq);
        UUID documentId = persistence.importDocument("<GAEB/>".getBytes(StandardCharsets.UTF_8), "a.x81", project).getId();
        UUID positionId = persistence.loadPositions(documentId).get(0).getId();
        editor.updatePosition(documentId, positionId, new PositionUpdateCommand(
                null, null, null, null, null, null, null, null, false, "A1", true));
        entityManager.flush();
        entityManager.clear();
        assertThat(persistence.loadPosition(positionId).orElseThrow().getUnitPrice()).isEqualByComparingTo("7.50");
    }

    private ByteArrayInputStream stream(String xml) {
        return new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
    }
}

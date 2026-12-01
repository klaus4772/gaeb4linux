package com.example.gaebviewer.infrastructure.editor.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;
import java.math.BigDecimal;

@Entity
@Table(name = "gaeb_internal_service")
public class GaebInternalServiceEntity {

    @Id
    private UUID id;

    @Column(name = "service_number", nullable = false, unique = true, length = 50)
    private String serviceNumber;

    @Column(name = "short_text", nullable = false, length = 100000)
    private String shortText;

    @Column(name = "long_text", nullable = false, length = 100000)
    private String longText;

    @Column(name = "boq_id")
    private UUID boqId;

    @Column(length = 20)
    private String unit;

    @Column(precision = 18, scale = 4)
    private BigDecimal quantity;

    @Column(name = "unit_price", precision = 18, scale = 4)
    private BigDecimal unitPrice;

    protected GaebInternalServiceEntity() {
        // JPA
    }

    public GaebInternalServiceEntity(UUID id, String serviceNumber, String shortText, String longText) {
        this.id = id;
        this.serviceNumber = serviceNumber;
        this.shortText = shortText;
        this.longText = longText;
    }

    public UUID getId() {
        return id;
    }

    public String getServiceNumber() {
        return serviceNumber;
    }

    public void setServiceNumber(String serviceNumber) {
        this.serviceNumber = serviceNumber;
    }

    public String getShortText() {
        return shortText;
    }

    public void setShortText(String shortText) {
        this.shortText = shortText;
    }

    public String getLongText() {
        return longText;
    }

    public void setLongText(String longText) {
        this.longText = longText;
    }

    public UUID getBoqId() { return boqId; }
    public void setBoqId(UUID boqId) { this.boqId = boqId; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
}

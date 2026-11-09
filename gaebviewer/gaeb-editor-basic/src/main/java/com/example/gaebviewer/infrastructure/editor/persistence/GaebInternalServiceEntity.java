package com.example.gaebviewer.infrastructure.editor.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "gaeb_internal_service")
public class GaebInternalServiceEntity {

    @Id
    private UUID id;

    @Column(name = "service_number", nullable = false, unique = true, length = 50)
    private String serviceNumber;

    @Column(name = "short_text", nullable = false, length = 255)
    private String shortText;

    @Column(name = "long_text", nullable = false, length = 4000)
    private String longText;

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
}

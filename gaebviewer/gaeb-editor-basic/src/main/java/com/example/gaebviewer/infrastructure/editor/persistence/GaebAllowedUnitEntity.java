package com.example.gaebviewer.infrastructure.editor.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "gaeb_allowed_unit")
public class GaebAllowedUnitEntity {

    @Id
    private UUID id;

    @Column(name = "unit", nullable = false, unique = true, length = 20)
    private String unit;

    @Column(name = "dimension", nullable = false)
    private int dimension;

    protected GaebAllowedUnitEntity() {
        // JPA
    }

    public GaebAllowedUnitEntity(UUID id, String unit, int dimension) {
        this.id = id;
        this.unit = unit;
        this.dimension = dimension;
    }

    public UUID getId() {
        return id;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public int getDimension() {
        return dimension;
    }

    public void setDimension(int dimension) {
        this.dimension = dimension;
    }
}

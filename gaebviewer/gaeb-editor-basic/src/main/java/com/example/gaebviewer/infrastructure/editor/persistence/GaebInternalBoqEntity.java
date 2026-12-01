package com.example.gaebviewer.infrastructure.editor.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "gaeb_internal_boq")
public class GaebInternalBoqEntity {
    @Id
    private UUID id;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(name = "is_master", nullable = false)
    private boolean master;

    protected GaebInternalBoqEntity() {
    }

    public GaebInternalBoqEntity(UUID id, String name, boolean master) {
        this.id = id;
        this.name = name;
        this.master = master;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public boolean isMaster() { return master; }
    public void setName(String name) { this.name = name; }
    public void setMaster(boolean master) { this.master = master; }
}

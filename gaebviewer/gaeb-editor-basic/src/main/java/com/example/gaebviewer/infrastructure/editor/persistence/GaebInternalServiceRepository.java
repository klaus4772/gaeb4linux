package com.example.gaebviewer.infrastructure.editor.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GaebInternalServiceRepository extends JpaRepository<GaebInternalServiceEntity, UUID> {

    List<GaebInternalServiceEntity> findAllByOrderByServiceNumberAsc();

    boolean existsByServiceNumber(String serviceNumber);
}

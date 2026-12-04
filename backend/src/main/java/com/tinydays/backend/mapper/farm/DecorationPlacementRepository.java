package com.tinydays.backend.mapper.farm;

import com.tinydays.backend.entity.farm.DecorationPlacement;

import java.util.*;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DecorationPlacementRepository extends JpaRepository<DecorationPlacement, UUID> {
    List<DecorationPlacement> findAllByFarmId(UUID farmId);

    long countByFarmIdAndItemId(UUID farmId, UUID itemId);
}

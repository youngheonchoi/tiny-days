package com.tinydays.backend.farm;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DecorationPlacementRepository extends JpaRepository<DecorationPlacement,UUID> {
    List<DecorationPlacement> findAllByFarmId(UUID farmId);
    long countByFarmIdAndItemId(UUID farmId, UUID itemId);
}

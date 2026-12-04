package com.tinydays.backend.mapper.farm;

import com.tinydays.backend.entity.farm.FarmInventoryItem;

import java.util.*;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FarmInventoryRepository extends JpaRepository<FarmInventoryItem, UUID> {
    List<FarmInventoryItem> findAllByFarmId(UUID farmId);

    Optional<FarmInventoryItem> findByFarmIdAndWorldAssetId(UUID farmId, UUID assetId);

    boolean existsByFarmIdAndWorldAssetId(UUID farmId, UUID assetId);

    boolean existsByWorldAssetId(UUID assetId);
}

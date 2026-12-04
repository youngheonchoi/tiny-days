package com.tinydays.backend.mapper.animal;

import com.tinydays.backend.entity.animal.AnimalAction;
import com.tinydays.backend.entity.animal.AnimalAsset;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface AnimalAssetRepository extends JpaRepository<AnimalAsset, UUID> {
    List<AnimalAsset> findByAnimalIdOrderByGrowthStageAscActionAsc(UUID animalId);

    Optional<AnimalAsset> findByAnimalIdAndGrowthStageAndAction(UUID animalId, int stage, AnimalAction action);

    List<AnimalAsset> findByAnimalIdIn(Collection<UUID> animalIds);
}

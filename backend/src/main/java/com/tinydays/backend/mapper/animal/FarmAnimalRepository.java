package com.tinydays.backend.mapper.animal;

import com.tinydays.backend.entity.animal.FarmAnimal;

import java.util.*;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FarmAnimalRepository extends JpaRepository<FarmAnimal, UUID> {
    @org.springframework.data.jpa.repository.Query("select a from FarmAnimal a where a.farmId=:farmId and a.sheltered=false")
    List<FarmAnimal> findByFarmId(@org.springframework.data.repository.query.Param("farmId") UUID farmId);

    @org.springframework.data.jpa.repository.Query(value="select count(*) from gm_animal_basket where farm_id=:farmId and opened_dtm is null", nativeQuery=true)
    long countPendingBaskets(@org.springframework.data.repository.query.Param("farmId") UUID farmId);

    boolean existsByFarmIdAndAnimalId(UUID farmId, UUID animalId);

    boolean existsByAnimalId(UUID animalId);
}

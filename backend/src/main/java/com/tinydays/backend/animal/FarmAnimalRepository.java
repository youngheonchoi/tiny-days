package com.tinydays.backend.animal;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FarmAnimalRepository extends JpaRepository<FarmAnimal,UUID> {
    List<FarmAnimal> findByFarmId(UUID farmId);
    boolean existsByFarmIdAndAnimalId(UUID farmId,UUID animalId);
    boolean existsByAnimalId(UUID animalId);
}

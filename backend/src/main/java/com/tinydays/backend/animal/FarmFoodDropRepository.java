package com.tinydays.backend.animal;

import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FarmFoodDropRepository extends JpaRepository<FarmFoodDrop,UUID> {
    List<FarmFoodDrop> findByFarmIdAndStatusOrderByCreatedAtAsc(UUID farmId,String status);
    List<FarmFoodDrop> findByFarmIdAndStatusAndExpiresAtLessThanEqual(UUID farmId,String status,Instant now);
}

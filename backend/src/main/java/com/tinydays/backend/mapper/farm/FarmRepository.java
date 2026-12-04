package com.tinydays.backend.mapper.farm;

import com.tinydays.backend.entity.farm.Farm;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface FarmRepository extends JpaRepository<Farm, UUID> {
    Optional<Farm> findByMemberId(UUID id);

    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, UUID id);
}

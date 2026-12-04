package com.tinydays.backend.mapper.animal;

import java.util.*;
import java.time.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AnimalCollectionMapper {
    private final JdbcTemplate jdbc;

    public AnimalCollectionMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int register(UUID farmId, UUID animalId) {
        return jdbc.update("insert into gm_animal_collection(farm_id,animal_id) select ?,? where not exists (select 1 from gm_animal_collection where farm_id=? and animal_id=?)", farmId, animalId, farmId, animalId);
    }

    public List<UUID> discoveredAnimalIds(UUID farmId) {
        return jdbc.query("select animal_id from gm_animal_collection where farm_id=?", (row, index) -> row.getObject(1, UUID.class), farmId);
    }
}

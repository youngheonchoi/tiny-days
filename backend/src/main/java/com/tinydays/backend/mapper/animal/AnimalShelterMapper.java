package com.tinydays.backend.mapper.animal;

import java.util.*;
import java.time.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AnimalShelterMapper {
    private final JdbcTemplate jdbc;

    public AnimalShelterMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<UUID> adoptedAnimalIds(UUID farmId, LocalDate visitDate) {
        return jdbc.query("select animal_id from gm_shelter_adoption where farm_id=? and visit_date=?", (row, index) -> row.getObject(1, UUID.class), farmId, visitDate);
    }

    public Integer adoptionCount(UUID farmId, UUID animalId, LocalDate visitDate) {
        return jdbc.queryForObject("select count(*) from gm_shelter_adoption where farm_id=? and animal_id=? and visit_date=?", Integer.class, farmId, animalId, visitDate);
    }

    public int insertAdoption(UUID farmId, UUID animalId, LocalDate visitDate) {
        return jdbc.update("insert into gm_shelter_adoption(farm_id,animal_id,visit_date) values(?,?,?)", farmId, animalId, visitDate);
    }
}

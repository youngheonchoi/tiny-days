package com.tinydays.backend.mapper.farm;

import java.util.*;
import java.time.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FarmTileMapper {
    private final JdbcTemplate jdbc;

    public FarmTileMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> ownedToyDefinitions(UUID farmId) {
        return jdbc.queryForList("select t.item_id,t.grade,t.intimacy_gain from gm_toy_item t join gm_inventory i on i.item_id=t.item_id where i.farm_id=?", farmId);
    }
}

package com.tinydays.backend.mapper.world;

import java.util.*;
import java.time.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class WorldAssetMapper {
    private final JdbcTemplate jdbc;

    public WorldAssetMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int insertDetail(String type, UUID itemId) {
        String detailTable = switch (type) {
            case "STRUCTURE" -> "gm_decoration_object";
            case "MAP_TILE" -> "gm_floor_object";
            case "TOY" -> "gm_toy_item";
            default -> throw new IllegalArgumentException("Unknown item type");
        };
        return jdbc.update("INSERT INTO " + detailTable + " (item_id) VALUES (?)", itemId);
    }

    public int updateToy(String grade, int intimacyGain, UUID itemId) {
        return jdbc.update("update gm_toy_item set grade=?,intimacy_gain=? where item_id=?", grade, intimacyGain, itemId);
    }

    public Map<String, Object> toyDefinition(UUID itemId) {
        return jdbc.queryForMap("select grade,intimacy_gain from gm_toy_item where item_id=?", itemId);
    }
}

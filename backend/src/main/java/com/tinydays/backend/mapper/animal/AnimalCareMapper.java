package com.tinydays.backend.mapper.animal;

import java.util.*;
import java.time.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AnimalCareMapper {
    private final JdbcTemplate jdbc;

    public AnimalCareMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int toyIntimacyGain(UUID itemId) {
        return jdbc.queryForObject("select intimacy_gain from gm_toy_item where item_id=?", Integer.class, itemId);
    }

    public int insertEvolution(UUID evolutionId, UUID ownedAnimalId, UUID fromAnimalId, UUID toAnimalId) {
        return jdbc.update("insert into gm_animal_evolution(evolution_id,farm_animal_id,from_animal_id,to_animal_id) values(?,?,?,?)", evolutionId, ownedAnimalId, fromAnimalId, toAnimalId);
    }

    public Map<String, Object> toyDefinition(UUID itemId) {
        return jdbc.queryForMap("select grade,intimacy_gain from gm_toy_item where item_id=?", itemId);
    }

    public List<Map<String, Object>> findPurchase(UUID purchaseId) {
        return jdbc.queryForList("select farm_id,item_id from gm_item_purchase where purchase_id=?", purchaseId);
    }

    public int insertPurchase(UUID purchaseId, UUID farmId, UUID itemId) {
        return jdbc.update("insert into gm_item_purchase(purchase_id,farm_id,item_id) values(?,?,?)", purchaseId, farmId, itemId);
    }

    public List<UUID> dueMemberIds(java.sql.Timestamp fullnessCutoff, java.sql.Timestamp dailyCutoff) {
        return jdbc.queryForList("select distinct f.member_id from gm_farm f join gm_farm_animal a on a.farm_id=f.farm_id join mb_member m on m.member_id=f.member_id where m.active=true and (a.state_check_dtm <= ? or a.daily_state_check_dtm < ?) limit 200", UUID.class, fullnessCutoff, dailyCutoff);
    }
}

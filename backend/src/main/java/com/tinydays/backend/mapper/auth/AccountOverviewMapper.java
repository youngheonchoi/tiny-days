package com.tinydays.backend.mapper.auth;

import com.tinydays.backend.dto.auth.AccountOverviewDtos.Activity;
import com.tinydays.backend.dto.auth.AccountOverviewDtos.Species;

import java.util.*;
import java.time.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccountOverviewMapper {
    private final JdbcTemplate jdbc;

    public AccountOverviewMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Long discoveredCount(UUID farmId) {
        return jdbc.queryForObject("select count(*) from gm_animal_collection where farm_id=?", Long.class, farmId);
    }

    public Long catalogCount(UUID farmId) {
        return jdbc.queryForObject("select count(*) from gm_animal a where a.active=true or exists(select 1 from gm_animal_collection c where c.animal_id=a.animal_id and c.farm_id=?)", Long.class, farmId);
    }

    public Long adoptionCount(UUID farmId) {
        return jdbc.queryForObject("select count(*) from gm_shelter_adoption where farm_id=?", Long.class, farmId);
    }

    public Long adoptionDayCount(UUID farmId) {
        return jdbc.queryForObject("select count(distinct visit_date) from gm_shelter_adoption where farm_id=?", Long.class, farmId);
    }

    public Long evolutionCount(UUID farmId) {
        return jdbc.queryForObject("select count(*) from gm_animal_evolution e join gm_farm_animal a on a.farm_animal_id=e.farm_animal_id where a.farm_id=?", Long.class, farmId);
    }

    public Long evolvedAnimalCount(UUID farmId) {
        return jdbc.queryForObject("select count(*) from gm_farm_animal f join gm_animal a on a.animal_id=f.animal_id where f.farm_id=? and f.sheltered=false and a.parent_animal_id is not null", Long.class, farmId);
    }

    public Long intakeCount(UUID farmId) {
        return jdbc.queryForObject("select count(*) from gm_shelter_intake s join gm_farm_animal a on a.farm_animal_id=s.farm_animal_id where a.farm_id=?", Long.class, farmId);
    }

    public Long inventoryTypeCount(UUID farmId) {
        return jdbc.queryForObject("select count(*) from gm_inventory where farm_id=?", Long.class, farmId);
    }

    public Long inventoryQuantity(UUID farmId) {
        return jdbc.queryForObject("select coalesce(sum(quantity),0) from gm_inventory where farm_id=?", Long.class, farmId);
    }

    public Long inventoryTypeCountByType(UUID farmId, String assetType) {
        return jdbc.queryForObject("select count(*) from gm_inventory where farm_id=? and asset_type=?", Long.class, farmId, assetType);
    }

    public Long inventoryQuantityByType(UUID farmId, String assetType) {
        return jdbc.queryForObject("select coalesce(sum(quantity),0) from gm_inventory where farm_id=? and asset_type=?", Long.class, farmId, assetType);
    }

    public Long placementCount(UUID farmId) {
        return jdbc.queryForObject("select count(*) from gm_decoration_placement where farm_id=?", Long.class, farmId);
    }

    public Long purchaseCount(UUID farmId) {
        return jdbc.queryForObject("select count(*) from gm_item_purchase where farm_id=?", Long.class, farmId);
    }

    public Long toyQuantityByGrade(UUID farmId, String grade) {
        return jdbc.queryForObject("select coalesce(sum(i.quantity),0) from gm_inventory i join gm_toy_item t on t.item_id=i.item_id where i.farm_id=? and t.grade=?", Long.class, farmId, grade);
    }

    public List<Species> species(UUID farmId) {
        return jdbc.query("select a.name,count(*) as n from gm_farm_animal f join gm_animal a on a.animal_id=f.animal_id where f.farm_id=? and f.sheltered=false group by a.name order by n desc,a.name", (r, n) -> new Species(r.getString("name"), r.getLong("n")), farmId);
    }

    public List<Activity> purchaseActivities(UUID farmId) {
        return jdbc.query("select a.name,p.reg_dtm from gm_item_purchase p join gm_item a on a.item_id=p.item_id where p.farm_id=? order by p.reg_dtm desc limit 10", (r, n) -> new Activity("아이템 구매", r.getString("name"), r.getTimestamp("reg_dtm").toInstant()), farmId);
    }

    public List<Activity> adoptionActivities(UUID farmId) {
        return jdbc.query("select a.name,p.reg_dtm from gm_shelter_adoption p join gm_animal a on a.animal_id=p.animal_id where p.farm_id=? order by p.reg_dtm desc limit 10", (r, n) -> new Activity("동물 입양", r.getString("name"), r.getTimestamp("reg_dtm").toInstant()), farmId);
    }

    public List<Activity> evolutionActivities(UUID farmId) {
        return jdbc.query("select a.name,e.reg_dtm from gm_animal_evolution e join gm_farm_animal f on f.farm_animal_id=e.farm_animal_id join gm_animal a on a.animal_id=e.to_animal_id where f.farm_id=? order by e.reg_dtm desc limit 10", (r, n) -> new Activity("동물 성장", r.getString("name"), r.getTimestamp("reg_dtm").toInstant()), farmId);
    }

    public List<Activity> intakeActivities(UUID farmId) {
        return jdbc.query("select coalesce(f.custom_name,a.name) as name,s.reg_dtm from gm_shelter_intake s join gm_farm_animal f on f.farm_animal_id=s.farm_animal_id join gm_animal a on a.animal_id=f.animal_id where f.farm_id=? order by s.reg_dtm desc limit 10", (r, n) -> new Activity("보호소로 보내기", r.getString("name"), r.getTimestamp("reg_dtm").toInstant()), farmId);
    }

    public java.sql.Timestamp farmCreatedAt(UUID farmId) {
        return jdbc.queryForObject("select reg_dtm from gm_farm where farm_id=?", java.sql.Timestamp.class, farmId);
    }
}

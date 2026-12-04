package com.tinydays.backend.mapper.animal;

import com.tinydays.backend.dto.animal.ShelterIntakeDtos.Entry;

import java.util.*;
import java.time.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ShelterIntakeMapper {
    private final JdbcTemplate jdbc;

    public ShelterIntakeMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int insertIntake(UUID intakeId, UUID ownedAnimalId, String reason) {
        return jdbc.update("insert into gm_shelter_intake(intake_id,farm_animal_id,reason,published) values(?,?,?,false)", intakeId, ownedAnimalId, reason);
    }

    public List<Entry> findEntries(UUID memberId, LocalDate visitDate, boolean admin, int offset) {
        return jdbc.query("""
                select s.intake_id,a.animal_id,coalesce(f.custom_name,a.name) as name,a.description,a.active,
                    exists(select 1 from gm_animal_asset asset where asset.animal_id=a.animal_id) as has_image,
                    s.reason,s.published,s.version,s.adopted_dtm,coalesce((select d.display_order from gm_shelter_daily_intake d where d.member_id=? and d.visit_date=? and d.intake_id=s.intake_id),0) as display_order
                from gm_shelter_intake s join gm_farm_animal f on f.farm_animal_id=s.farm_animal_id
                join gm_animal a on a.animal_id=f.animal_id
                where (? or (s.published=true and a.active=true and exists (
                    select 1 from gm_shelter_daily_intake d where d.member_id=? and d.visit_date=? and d.intake_id=s.intake_id
                ))) order by display_order,s.reg_dtm desc,s.intake_id limit 20 offset ?
                """, (row, index) -> new Entry(row.getObject("intake_id", UUID.class), row.getObject("animal_id", UUID.class),
                row.getString("name"), row.getString("description"), row.getBoolean("active"), row.getBoolean("has_image"),
                row.getString("reason"), row.getBoolean("published"), row.getLong("version"), row.getTimestamp("adopted_dtm") != null), memberId, visitDate, admin, memberId, visitDate, offset);
    }

    public Integer dayCount(UUID memberId, LocalDate visitDate) {
        return jdbc.queryForObject("select count(*) from gm_shelter_intake_day where member_id=? and visit_date=?", Integer.class, memberId, visitDate);
    }

    public List<UUID> candidateIds(java.sql.Timestamp registeredBefore) {
        return jdbc.query("select s.intake_id from gm_shelter_intake s join gm_farm_animal f on f.farm_animal_id=s.farm_animal_id join gm_animal a on a.animal_id=f.animal_id where s.published=true and s.adopted_dtm is null and f.sheltered=true and a.active=true and s.reg_dtm<=?", (row, index) -> row.getObject(1, UUID.class), registeredBefore);
    }

    public int insertDay(UUID memberId, LocalDate visitDate) {
        return jdbc.update("insert into gm_shelter_intake_day(member_id,visit_date) values(?,?)", memberId, visitDate);
    }

    public int insertDailyIntake(UUID memberId, LocalDate visitDate, UUID intakeId, int displayOrder) {
        return jdbc.update("insert into gm_shelter_daily_intake(member_id,visit_date,intake_id,display_order) values(?,?,?,?)", memberId, visitDate, intakeId, displayOrder);
    }

    public Integer adoptionCount(UUID farmId, LocalDate visitDate) {
        return jdbc.queryForObject("select count(*) from gm_shelter_intake_adoption where farm_id=? and visit_date=?", Integer.class, farmId, visitDate);
    }

    public List<Map<String, Object>> findAdoption(UUID farmId, LocalDate visitDate) {
        return jdbc.queryForList("select intake_id from gm_shelter_intake_adoption where farm_id=? and visit_date=?", farmId, visitDate);
    }

    public List<Map<String, Object>> lockIntake(UUID intakeId) {
        return jdbc.queryForList("select farm_animal_id,published,adopted_dtm from gm_shelter_intake where intake_id=? for update", intakeId);
    }

    public Integer dailyIntakeCount(UUID memberId, LocalDate visitDate, UUID intakeId) {
        return jdbc.queryForObject("select count(*) from gm_shelter_daily_intake where member_id=? and visit_date=? and intake_id=?", Integer.class, memberId, visitDate, intakeId);
    }

    public Boolean animalActive(UUID animalId) {
        return jdbc.queryForObject("select active from gm_animal where animal_id=?", Boolean.class, animalId);
    }

    public int markAdopted(UUID adoptedAnimalId, UUID intakeId) {
        return jdbc.update("update gm_shelter_intake set adopted_dtm=CURRENT_TIMESTAMP,adopted_animal_id=?,version=version+1 where intake_id=?", adoptedAnimalId, intakeId);
    }

    public int insertAdoption(UUID farmId, LocalDate visitDate, UUID intakeId) {
        return jdbc.update("insert into gm_shelter_intake_adoption(farm_id,visit_date,intake_id) values(?,?,?)", farmId, visitDate, intakeId);
    }

    public int moderate(String reason, boolean published, UUID intakeId, long version) {
        return jdbc.update("update gm_shelter_intake set reason=?,published=?,version=version+1 where intake_id=? and version=?", reason, published, intakeId, version);
    }
}

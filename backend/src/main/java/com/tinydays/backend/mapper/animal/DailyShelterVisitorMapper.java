package com.tinydays.backend.mapper.animal;

import java.util.*;
import java.time.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DailyShelterVisitorMapper {
    private final JdbcTemplate jdbc;

    public DailyShelterVisitorMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<UUID> visitorIds(UUID memberId, LocalDate visitDate) {
        return jdbc.query("select animal_id from gm_shelter_daily_visitor where member_id=? and visit_date=? order by animal_id", (row, index) -> row.getObject(1, UUID.class), memberId, visitDate);
    }

    public Integer dayCount(UUID memberId, LocalDate visitDate) {
        return jdbc.queryForObject("select count(*) from gm_shelter_visitor_day where member_id=? and visit_date=?", Integer.class, memberId, visitDate);
    }

    public int insertDay(UUID memberId, LocalDate visitDate) {
        return jdbc.update("insert into gm_shelter_visitor_day(member_id,visit_date) values(?,?)", memberId, visitDate);
    }

    public int insertVisitor(UUID memberId, LocalDate visitDate, UUID animalId) {
        return jdbc.update("insert into gm_shelter_daily_visitor(member_id,visit_date,animal_id) values(?,?,?)", memberId, visitDate, animalId);
    }
}

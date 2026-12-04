package com.tinydays.backend.mapper.farm;

import com.tinydays.backend.dto.farm.FarmGiftRow;

import java.util.*;
import java.time.*;
import java.sql.Timestamp;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FarmGiftMapper {
    private final JdbcTemplate jdbc;

    public FarmGiftMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<FarmGiftRow> findRows(UUID farmId) {
        return jdbc.query("select * from gm_farm_gift where farm_id=?", (r, n) -> new FarmGiftRow(r.getObject("cycle_date", LocalDate.class), r.getInt("collected_count"), r.getInt("active_seconds"), r.getTimestamp("last_visit_dtm").toInstant(), r.getObject("pending_gift_id", UUID.class), (Double) r.getObject("gift_position"), r.getObject("last_collected_id", UUID.class), r.getTimestamp("pending_expires_dtm") == null ? null : r.getTimestamp("pending_expires_dtm").toInstant()), farmId);
    }

    public void save(UUID farmId, FarmGiftRow row) {
        // PostgreSQL JDBC cannot infer a SQL type for java.time.Instant.
        var lastVisit = Timestamp.from(row.lastVisit());
        var expiresAt = row.expiresAt() == null ? null : Timestamp.from(row.expiresAt());
        int changed = jdbc.update("update gm_farm_gift set cycle_date=?,collected_count=?,active_seconds=?,last_visit_dtm=?,pending_gift_id=?,gift_position=?,last_collected_id=?,pending_expires_dtm=? where farm_id=?", row.cycle(), row.count(), row.seconds(), lastVisit, row.pending(), row.position(), row.lastCollected(), expiresAt, farmId);
        if (changed == 0)
            jdbc.update("insert into gm_farm_gift(farm_id,cycle_date,collected_count,active_seconds,last_visit_dtm,pending_gift_id,gift_position,last_collected_id,pending_expires_dtm) values(?,?,?,?,?,?,?,?,?)", farmId, row.cycle(), row.count(), row.seconds(), lastVisit, row.pending(), row.position(), row.lastCollected(), expiresAt);
    }
}

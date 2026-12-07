package com.tinydays.backend.mapper.farm;

import com.tinydays.backend.dto.farm.FarmGiftRow;
import java.util.*;
import java.time.LocalDate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FarmGiftMapper {
    private final JdbcTemplate jdbc;
    public FarmGiftMapper(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<FarmGiftRow> findRows(UUID farmId) {
        return jdbc.query("select cycle_date,collected_count,last_collected_id from gm_farm_gift where farm_id=?",
                (r, n) -> new FarmGiftRow(r.getObject("cycle_date", LocalDate.class), r.getInt("collected_count"),
                        r.getObject("last_collected_id", UUID.class)), farmId);
    }

    public void save(UUID farmId, FarmGiftRow row) {
        int changed = jdbc.update("update gm_farm_gift set cycle_date=?,collected_count=?,last_collected_id=? where farm_id=?",
                row.cycle(), row.count(), row.lastCollected(), farmId);
        if (changed == 0)
            jdbc.update("insert into gm_farm_gift(farm_id,cycle_date,collected_count,last_collected_id) values(?,?,?,?)",
                    farmId, row.cycle(), row.count(), row.lastCollected());
    }
}

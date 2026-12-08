package com.tinydays.backend.mapper.farm;

import java.time.Instant;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AnimalBasketMapper {
    private final JdbcTemplate jdbc;
    public AnimalBasketMapper(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public record Schedule(Instant arrivalAt, boolean first) {}
    public record Basket(UUID id, Instant readyAt) {}
    // Caller holds the member lock shared with withdrawal and farm mutations.
    public Schedule schedule(UUID farm, Instant now) {
        var rows = jdbc.query("select arrival_dtm, first_basket from gm_basket_schedule where farm_id=?",
                (r,n) -> new Schedule(r.getTimestamp(1).toInstant(), r.getBoolean(2)), farm);
        if (!rows.isEmpty()) return rows.getFirst();
        jdbc.update("insert into gm_basket_schedule(farm_id,arrival_dtm,first_basket) values(?,?,true)", farm, Timestamp.from(now));
        return new Schedule(now, true);
    }
    public void next(UUID farm, Instant arrival) {
        jdbc.update("update gm_basket_schedule set arrival_dtm=?,first_basket=false where farm_id=?", Timestamp.from(arrival), farm);
    }
    public List<Basket> pending(UUID farm) {
        return jdbc.query("select basket_id,ready_dtm from gm_animal_basket where farm_id=? and opened_dtm is null order by collected_dtm,basket_id",
                (r,n) -> new Basket(r.getObject(1,UUID.class),r.getTimestamp(2).toInstant()), farm);
    }
    public boolean collected(UUID farm, UUID source) {
        return jdbc.queryForObject("select count(*) from gm_animal_basket where farm_id=? and source_id=?", Integer.class, farm, source) > 0;
    }
    public void collect(UUID farm, UUID source, Instant now, Instant ready) {
        jdbc.update("insert into gm_animal_basket(basket_id,farm_id,source_id,collected_dtm,ready_dtm) values(?,?,?,?,?)",
                UUID.randomUUID(),farm,source,Timestamp.from(now),Timestamp.from(ready));
    }
    public void opened(UUID farm, UUID basket, Instant now) {
        jdbc.update("update gm_animal_basket set opened_dtm=? where farm_id=? and basket_id=? and opened_dtm is null",Timestamp.from(now),farm,basket);
    }
    public boolean wasOpened(UUID farm, UUID basket) {
        return jdbc.queryForObject("select count(*) from gm_animal_basket where farm_id=? and basket_id=? and opened_dtm is not null",Integer.class,farm,basket)>0;
    }
}

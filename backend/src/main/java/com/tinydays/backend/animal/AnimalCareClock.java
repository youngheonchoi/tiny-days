package com.tinydays.backend.animal;

import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
public class AnimalCareClock {
    private final JdbcTemplate jdbc;
    private final AnimalCareService care;
    private final FarmFoodService food;
    public AnimalCareClock(JdbcTemplate jdbc,AnimalCareService care,FarmFoodService food) { this.jdbc=jdbc; this.care=care; this.food=food; }
    @Scheduled(fixedDelay=60000,initialDelay=60000)
    public void tick() {
        // Bounded batches; each farm commits separately. Requests also catch up immediately.
        var ids=jdbc.queryForList("select distinct f.member_id from gm_farm f join gm_farm_animal a on a.farm_id=f.farm_id join mb_member m on m.member_id=f.member_id where m.active=true and a.state_check_dtm <= ? limit 200",UUID.class,java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(3600)));
        for(var id:ids) try { care.refresh(id); }
        catch(RuntimeException ex) { LoggerFactory.getLogger(getClass()).warn("동물 상태 반영 실패 memberId={}",id,ex); }
        var pending=jdbc.queryForList("select distinct f.member_id from gm_farm f join gm_food_drop d on d.farm_id=f.farm_id where d.status='ACTIVE' and d.expires_dtm <= ? limit 200",UUID.class,java.sql.Timestamp.from(java.time.Instant.now()));
        for(var id:pending) try { food.reclaim(id); }
        catch(RuntimeException ex) { LoggerFactory.getLogger(getClass()).warn("남은 먹이 회수 실패 memberId={}",id,ex); }
    }
}

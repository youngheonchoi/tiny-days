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
    public AnimalCareClock(JdbcTemplate jdbc,AnimalCareService care) { this.jdbc=jdbc; this.care=care; }
    @Scheduled(fixedDelay=60000,initialDelay=60000)
    public void tick() {
        // Bounded batches; each farm commits separately. Requests also catch up immediately.
        var now=java.time.Instant.now();
        var ids=jdbc.queryForList("select distinct f.member_id from gm_farm f join gm_farm_animal a on a.farm_id=f.farm_id join mb_member m on m.member_id=f.member_id where m.active=true and (a.state_check_dtm <= ? or a.daily_state_check_dtm < ?) limit 200",UUID.class,java.sql.Timestamp.from(now.minusSeconds(3600)),java.sql.Timestamp.from(now.truncatedTo(java.time.temporal.ChronoUnit.DAYS)));
        for(var id:ids) try { care.refresh(id); }
        catch(RuntimeException ex) { LoggerFactory.getLogger(getClass()).warn("동물 상태 반영 실패 memberId={}",id,ex); }
    }
}

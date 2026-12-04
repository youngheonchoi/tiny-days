package com.tinydays.backend.scheduler;

import com.tinydays.backend.mapper.animal.AnimalCareMapper;
import com.tinydays.backend.service.animal.AnimalCareService;

import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
public class AnimalCareClock {
    private final AnimalCareMapper mapper;
    private final AnimalCareService care;

    public AnimalCareClock(AnimalCareMapper mapper, AnimalCareService care) {
        this.mapper = mapper;
        this.care = care;
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void tick() {
        // Bounded batches; each farm commits separately. Requests also catch up immediately.
        var now = java.time.Instant.now();
        var ids = mapper.dueMemberIds(java.sql.Timestamp.from(now.minusSeconds(3600)), java.sql.Timestamp.from(now.truncatedTo(java.time.temporal.ChronoUnit.DAYS)));
        for (var id : ids)
            try {
                care.refresh(id);
            } catch (RuntimeException ex) {
                LoggerFactory.getLogger(getClass()).warn("동물 상태 반영 실패 memberId={}", id, ex);
            }
    }
}

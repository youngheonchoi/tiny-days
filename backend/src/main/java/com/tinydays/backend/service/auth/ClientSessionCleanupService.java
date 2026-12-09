package com.tinydays.backend.service.auth;

import com.tinydays.backend.mapper.auth.ClientSessionRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.time.Instant;

@Service
public class ClientSessionCleanupService {
    private final ClientSessionRepository sessions;

    public ClientSessionCleanupService(ClientSessionRepository sessions) {
        this.sessions = sessions;
    }

    // Run once after startup, then hourly. The repository performs one atomic delete.
    @Scheduled(fixedDelay = 3_600_000)
    public void deleteExpiredSessions() {
        sessions.deleteExpired(Instant.now());
    }
}

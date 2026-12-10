package com.tinydays.backend.service.friend;

import com.tinydays.backend.mapper.friend.FriendMapper;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;

@Service
public class FriendCleanupService {
    private final FriendMapper mapper;
    public FriendCleanupService(FriendMapper mapper) { this.mapper=mapper; }
    @Scheduled(initialDelay=60000, fixedDelay=3600000)
    @Transactional
    public void cleanup() { mapper.cleanup(Instant.now()); }
}

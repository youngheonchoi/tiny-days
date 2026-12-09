package com.tinydays.backend.mapper.auth;

import com.tinydays.backend.entity.auth.ClientSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.time.Instant;

public interface ClientSessionRepository extends JpaRepository<ClientSession, UUID> {
    Optional<ClientSession> findByTokenHash(String hash);

    @Transactional
    @Modifying
    @Query("delete from ClientSession s where s.expiresAt <= :cutoff")
    int deleteExpired(@Param("cutoff") Instant cutoff);
}

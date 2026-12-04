package com.tinydays.backend.mapper.auth;

import com.tinydays.backend.entity.auth.ClientSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface ClientSessionRepository extends JpaRepository<ClientSession, UUID> {
    Optional<ClientSession> findByTokenHash(String hash);
}

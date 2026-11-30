package com.tinydays.backend.auth;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface ClientSessionRepository extends JpaRepository<ClientSession,UUID>{
 Optional<ClientSession> findByTokenHash(String hash);
}

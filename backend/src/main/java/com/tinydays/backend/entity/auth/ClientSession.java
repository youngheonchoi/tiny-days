package com.tinydays.backend.entity.auth;

import jakarta.persistence.*;

import java.util.UUID;
import java.time.Instant;

@Entity
@Table(name = "mb_member_session", uniqueConstraints = @UniqueConstraint(name = "uq_mb_member_session_token_hash", columnNames = "token_hash"))
public class ClientSession {
    @Id
    @Column(name = "member_session_id", nullable = false)
    private UUID id;
    @Column(name = "member_id", nullable = false)
    private UUID memberId;
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;
    @Column(name = "reg_dtm", nullable = false)
    private Instant createdAt;
    @Column(name = "expires_dtm", nullable = false)
    private Instant expiresAt;

    protected ClientSession() {
    }

    public ClientSession(UUID memberId, String hash) {
        id = UUID.randomUUID();
        this.memberId = memberId;
        tokenHash = hash;
        createdAt = Instant.now();
        expiresAt = createdAt.plusSeconds(60 * 60 * 24 * 30);
    }

    public UUID getMemberId() {
        return memberId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}

package com.tinydays.backend.entity.member;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "mb_member", uniqueConstraints = @UniqueConstraint(name = "uq_mb_member_email", columnNames = "email"))
public class Member {
    @Id
    @Column(name = "member_id", nullable = false)
    private UUID id;
    @Column(nullable = false, length = 254)
    private String email;
    @Column(nullable = false, length = 40)
    private String nickname;
    @Column(nullable = false)
    private boolean active;
    @Version
    private long version;
    @Column(name = "reg_dtm", nullable = false)
    private Instant createdAt;
    @Column(name = "mod_dtm", nullable = false)
    private Instant updatedAt;
    @Column(name = "last_login_dtm")
    private Instant lastLoginAt;

    protected Member() {
    }

    public Member(String email, String nickname) {
        String normalized = Objects.requireNonNull(email).strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > 254 || !normalized.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
            throw new IllegalArgumentException("올바른 이메일을 입력해주세요.");
        id = UUID.randomUUID();
        this.email = normalized;
        createdAt = Instant.now();
        update(nickname, true);
    }

    public void update(String nickname, boolean active) {
        String value = Objects.requireNonNull(nickname).strip();
        if (value.isEmpty() || value.length() > 40) throw new IllegalArgumentException("닉네임은 1~40자로 입력해주세요.");
        this.nickname = value;
        this.active = active;
        updatedAt = Instant.now();
    }

    public void recordLogin() {
        lastLoginAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getNickname() {
        return nickname;
    }

    public boolean isActive() {
        return active;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }
}

package com.tinydays.backend.entity.admin;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ad_admin", uniqueConstraints = @UniqueConstraint(name = "uq_ad_admin_login_id", columnNames = "login_id"))
public class AdminAccount {
    @Id
    @Column(name = "admin_id", nullable = false)
    private UUID id;
    @Column(name = "login_id", nullable = false, length = 50)
    private String loginId;
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;
    @Column(name = "display_name", nullable = false, length = 80)
    private String displayName;
    @Column(nullable = false)
    private boolean active;
    @Version
    private long version;
    @Column(name = "mod_dtm", nullable = false)
    private Instant updatedAt;
    @Column(name = "reg_dtm", nullable = false)
    private Instant createdAt;
    @Column(name = "last_login_dtm")
    private Instant lastLoginAt;

    protected AdminAccount() {
    }

    public AdminAccount(String loginId, String passwordHash, String displayName) {
        this.id = UUID.randomUUID();
        this.loginId = loginId;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.active = true;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public void update(String displayName, boolean active, String passwordHash) {
        this.displayName = displayName;
        this.active = active;
        if (passwordHash != null) this.passwordHash = passwordHash;
        updatedAt = Instant.now();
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

    public UUID getId() {
        return id;
    }

    public String getLoginId() {
        return loginId;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isActive() {
        return active;
    }

    public void recordLogin() {
        lastLoginAt = Instant.now();
    }
}

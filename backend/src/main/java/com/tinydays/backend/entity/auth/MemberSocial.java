package com.tinydays.backend.entity.auth;

import jakarta.persistence.*;

import java.util.UUID;
import java.time.Instant;

@Entity
@Table(name = "mb_member_social", uniqueConstraints = {
        @UniqueConstraint(name = "uq_mb_member_social_provider_subject", columnNames = {"provider", "subject"}),
        @UniqueConstraint(name = "uq_mb_member_social_member_id_provider", columnNames = {"member_id", "provider"})})
public class MemberSocial {
    @Id
    @Column(name = "member_social_id", nullable = false)
    private UUID id;
    @Column(name = "member_id", nullable = false)
    private UUID memberId;
    @Column(nullable = false, length = 16)
    private String provider;
    @Column(nullable = false, length = 255)
    private String subject;
    @Column(name = "reg_dtm", nullable = false)
    private Instant createdAt;

    protected MemberSocial() {
    }

    public MemberSocial(UUID memberId, String subject) {
        id = UUID.randomUUID();
        this.memberId = memberId;
        this.subject = subject;
        provider = "GOOGLE";
        createdAt = Instant.now();
    }

    public UUID getMemberId() {
        return memberId;
    }
}

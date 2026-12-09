package com.tinydays.backend.service.auth;

import com.tinydays.backend.entity.member.Member;
import com.tinydays.backend.mapper.auth.ClientSessionRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class ClientSessionCleanupTests {
    @Autowired ClientSessionCleanupService cleanup;
    @Autowired ClientSessionRepository sessions;
    @Autowired ClientAccountService accounts;
    @Autowired MemberRepository members;
    @Autowired JdbcTemplate jdbc;

    private UUID member() {
        return members.saveAndFlush(new Member(UUID.randomUUID() + "@example.com", "농장주")).getId();
    }

    private void expires(String token, Instant expiry) {
        jdbc.update("update mb_member_session set expires_dtm=? where token_hash=?",
                Timestamp.from(expiry), ClientAccountService.hash(token));
    }

    @Test void cleanupDeletesOnlyExpiredSessionsAndPreservesAccountsFarmsAndActiveSessions() {
        UUID owner = member(), other = member();
        accounts.createFarm(owner, Map.of("name", "정리" + UUID.randomUUID().toString().substring(0, 6)));
        String expired = accounts.issueSession(owner);
        String active = accounts.issueSession(owner);
        String otherExpired = accounts.issueSession(other);
        String otherActive = accounts.issueSession(other);
        expires(expired, Instant.now().minusSeconds(60));
        expires(otherExpired, Instant.now().minusSeconds(60));
        assertThatThrownBy(() -> accounts.authenticate(expired)).isInstanceOf(ResponseStatusException.class);
        var farmBefore = jdbc.queryForMap("select * from gm_farm where member_id=?", owner);

        cleanup.deleteExpiredSessions();
        cleanup.deleteExpiredSessions(); // Repeating cleanup is safe.

        assertThat(sessions.findByTokenHash(ClientAccountService.hash(expired))).isEmpty();
        assertThat(sessions.findByTokenHash(ClientAccountService.hash(otherExpired))).isEmpty();
        assertThat(accounts.authenticate(active)).isEqualTo(owner);
        assertThat(accounts.authenticate(otherActive)).isEqualTo(other);
        assertThat(members.existsById(owner)).isTrue();
        assertThat(members.existsById(other)).isTrue();
        assertThat(jdbc.queryForMap("select * from gm_farm where member_id=?", owner)).isEqualTo(farmBefore);
        assertThat(jdbc.queryForObject("select count(*) from gm_farm where member_id=?", Integer.class, other)).isZero();
        assertThatThrownBy(() -> accounts.authenticate(expired)).isInstanceOf(ResponseStatusException.class);
    }

    @Test void expiryEqualToCutoffIsDeletedButLaterExpiryIsPreserved() {
        UUID member = member();
        String before = accounts.issueSession(member), equal = accounts.issueSession(member), after = accounts.issueSession(member);
        Instant cutoff = Instant.now().minusSeconds(3600).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        expires(before, cutoff.minusSeconds(1));
        expires(equal, cutoff);
        expires(after, cutoff.plusSeconds(1));
        sessions.deleteExpired(cutoff);
        assertThat(sessions.findByTokenHash(ClientAccountService.hash(before))).isEmpty();
        assertThat(sessions.findByTokenHash(ClientAccountService.hash(equal))).isEmpty();
        assertThat(sessions.findByTokenHash(ClientAccountService.hash(after))).isPresent();
    }
}

package com.tinydays.backend.farm;

import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.member.Member;
import com.tinydays.backend.mapper.farm.*;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.service.farm.FarmGiftService;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class FarmGiftJdbcTests {
    private final Member member = new Member("gift-jdbc@example.com", "owner");
    private final Farm farm = new Farm(member.getId(), "gift");
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-07T10:59:59Z"));
    private FarmGiftService gifts;
    private JdbcTemplate jdbc;

    @BeforeEach void prepare() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        Flyway.configure().dataSource(source).load().migrate();
        jdbc = new JdbcTemplate(source);
        jdbc.update("insert into mb_member(member_id,email,nickname,reg_dtm,mod_dtm) values(?,?,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",member.getId(),member.getEmail(),"owner");
        jdbc.update("insert into gm_farm(farm_id,member_id,name,reg_dtm) values(?,?,?,CURRENT_TIMESTAMP)",farm.getId(),member.getId(),"gift");
        var members = mock(MemberRepository.class);
        var farms = mock(FarmRepository.class);
        when(members.lockById(member.getId())).thenReturn(Optional.of(member));
        when(farms.findByMemberId(member.getId())).thenReturn(Optional.of(farm));
        var clock = mock(Clock.class);
        when(clock.instant()).thenAnswer(call -> now.get());
        gifts = new FarmGiftService(members, farms, new FarmGiftMapper(jdbc), clock);
    }

    @Test void readsDoNotPersistAndMissedHoursNeverAccumulate() {
        var first = gifts.visit(member.getId());
        assertThat(first.giftId()).isEqualTo(UUID.fromString("00000000-0000-4000-8000-000000079d7a"));
        now.set(now.get().plusSeconds(7 * 3600));
        var later = gifts.visit(member.getId());
        assertThat(later.giftId()).isNotEqualTo(first.giftId());
        assertThat(later.remaining()).isEqualTo(5);
        assertThat(jdbc.queryForObject("select count(*) from gm_farm_gift",Integer.class)).isZero();
        assertThatThrownBy(() -> gifts.collect(member.getId(),first.giftId())).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> gifts.collect(member.getId(),FarmGiftService.giftId(now.get().plusSeconds(3600)))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(farm.getPoints()).isZero();
    }

    @Test void hourlyReplacementDuplicateProtectionDailyLimitAndNineAmReset() {
        for (int i=0;i<5;i++) {
            var id = gifts.visit(member.getId()).giftId();
            assertThat(id).isNotNull();
            assertThat(gifts.collect(member.getId(),id).collected()).isTrue();
            assertThat(gifts.collect(member.getId(),id).collected()).isFalse();
            assertThat(gifts.visit(member.getId()).giftId()).isNull();
            now.set(now.get().plusSeconds(3600));
        }
        assertThat(gifts.visit(member.getId()).remaining()).isZero();
        assertThat(gifts.visit(member.getId()).giftId()).isNull();
        assertThatThrownBy(() -> gifts.collect(member.getId(),FarmGiftService.giftId(now.get()))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(farm.getPoints()).isEqualTo(250);
        assertThat(farm.getExperiencePoints()).isZero();
        now.set(Instant.parse("2026-12-07T23:59:59Z"));
        assertThat(gifts.visit(member.getId()).remaining()).isZero();
        now.set(now.get().plusSeconds(1));
        assertThat(gifts.visit(member.getId()).remaining()).isEqualTo(5);
        assertThat(gifts.collect(member.getId(),gifts.visit(member.getId()).giftId()).remaining()).isEqualTo(4);
        assertThat(farm.getPoints()).isEqualTo(300);
    }

    @Test void uncollectedGiftSurvivesFiveMinutesAndChangesOnlyAtTheHour() {
        now.set(Instant.parse("2026-12-07T10:01:00Z"));
        var first = gifts.visit(member.getId()).giftId();
        now.set(now.get().plusSeconds(600));
        assertThat(gifts.visit(member.getId()).giftId()).isEqualTo(first);
        now.set(Instant.parse("2026-12-07T11:00:00Z"));
        assertThat(gifts.visit(member.getId()).giftId()).isNotEqualTo(first);
        assertThatThrownBy(() -> gifts.collect(member.getId(),first)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(gifts.visit(member.getId()).remaining()).isEqualTo(5);
    }
}

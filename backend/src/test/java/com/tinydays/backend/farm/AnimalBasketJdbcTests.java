package com.tinydays.backend.farm;

import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.member.Member;
import com.tinydays.backend.mapper.farm.*;
import com.tinydays.backend.mapper.animal.*;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.service.farm.AnimalBasketService;
import com.tinydays.backend.service.animal.AnimalCollectionService;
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

class AnimalBasketJdbcTests {
    private final Member member = new Member("basket@example.com", "owner");
    private final Farm farm = new Farm(member.getId(), "basket");
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-08T00:00:00.123Z"));
    private AnimalBasketService baskets;
    private JdbcTemplate jdbc;

    @BeforeEach void prepare() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        Flyway.configure().dataSource(source).load().migrate();
        jdbc = new JdbcTemplate(source);
        jdbc.update("insert into mb_member(member_id,email,nickname,reg_dtm,mod_dtm) values(?,?,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",member.getId(),member.getEmail(),"owner");
        jdbc.update("insert into gm_farm(farm_id,member_id,name,reg_dtm) values(?,?,?,CURRENT_TIMESTAMP)",farm.getId(),member.getId(),"basket");
        var members = mock(MemberRepository.class);
        var farms = mock(FarmRepository.class);
        when(members.lockById(member.getId())).thenReturn(Optional.of(member));
        when(farms.findByMemberId(member.getId())).thenReturn(Optional.of(farm));
        var clock = mock(Clock.class);
        when(clock.instant()).thenAnswer(call -> now.get());
        baskets = new AnimalBasketService(members,farms,new AnimalBasketMapper(jdbc),mock(FarmAnimalRepository.class),
                mock(AnimalRepository.class),mock(AnimalAssetRepository.class),mock(AnimalCollectionService.class),clock);
    }
    UUID source(AnimalBasketService.State state) { return AnimalBasketService.sourceId(state.arrivalAt()); }

    @Test void firstDropSurvivesReopeningAndIsReadyImmediatelyAndDuplicatePickupDoesNotShiftSchedule() {
        var first=baskets.visit(member.getId());
        now.set(now.get().plusSeconds(86400));
        assertThat(baskets.visit(member.getId()).arrivalAt()).isEqualTo(first.arrivalAt());
        var received=baskets.collect(member.getId(),source(first));
        assertThat(received.baskets()).hasSize(1);
        assertThat(received.baskets().getFirst().readyAt()).isEqualTo(now.get());
        assertThat(received.arrivalAt()).isEqualTo(now.get().plusSeconds(21600));
        now.set(now.get().plusSeconds(3600));
        var duplicate=baskets.collect(member.getId(),source(first));
        assertThat(duplicate.baskets()).isEqualTo(received.baskets());
        assertThat(duplicate.arrivalAt()).isEqualTo(received.arrivalAt());
    }
    @Test void normalDropExpiresExactlyAfterThreeHoursAndMissedDropsNeverAccumulate() {
        baskets.collect(member.getId(),source(baskets.visit(member.getId())));
        now.set(now.get().plusSeconds(21600));
        var next=baskets.visit(member.getId());
        now.set(now.get().plusSeconds(10800));
        assertThatThrownBy(() -> baskets.collect(member.getId(),source(next))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        now.set(now.get().plusSeconds(21600));
        var later=baskets.visit(member.getId());
        assertThat(later.arrivalAt()).isEqualTo(now.get());
        assertThat(later.baskets()).hasSize(1);
        var collected=baskets.collect(member.getId(),source(later));
        assertThat(collected.baskets()).hasSize(2);
        assertThat(collected.baskets().getLast().readyAt()).isEqualTo(now.get().plusSeconds(10800));
        assertThatThrownBy(() -> baskets.open(member.getId(),collected.baskets().getLast().id())).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        now.set(now.get().plusSeconds(10800));
        // No eligible animals: keep the ready basket intact.
        assertThatThrownBy(() -> baskets.open(member.getId(),collected.baskets().getLast().id())).hasMessageContaining("준비 중");
        assertThat(baskets.visit(member.getId()).baskets()).hasSize(2);
        assertThat(farm.getPoints()).isZero();
    }
    @Test void pendingBasketsReserveCapacityAndForgedDropsCannotBeCollected() {
        assertThatThrownBy(() -> baskets.collect(member.getId(),UUID.randomUUID())).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        for (int i=0;i<3;i++) {
            baskets.collect(member.getId(),source(baskets.visit(member.getId())));
            now.set(now.get().plusSeconds(21600));
        }
        assertThatThrownBy(() -> baskets.collect(member.getId(),source(baskets.visit(member.getId())))).hasMessageContaining("가득");
        assertThat(baskets.visit(member.getId()).baskets()).hasSize(3);
    }
}

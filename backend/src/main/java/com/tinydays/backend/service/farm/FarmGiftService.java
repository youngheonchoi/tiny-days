package com.tinydays.backend.service.farm;

import com.tinydays.backend.dto.farm.FarmGiftRow;

import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.mapper.farm.FarmGiftMapper;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;

import java.time.*;
import java.util.UUID;
import java.security.SecureRandom;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class FarmGiftService {
    private static final int DAILY_LIMIT = 5;
    private final MemberRepository members;
    private final FarmRepository farms;
    private final FarmGiftMapper mapper;
    private final SecureRandom random = new SecureRandom();

    public FarmGiftService(MemberRepository members, FarmRepository farms, FarmGiftMapper mapper) {
        this.members = members;
        this.farms = farms;
        this.mapper = mapper;
    }

    public record State(UUID giftId, Double position, int reward, int remaining, String points, boolean collected,
                        Instant expiresAt, Instant serverTime) {
    }

    private Farm lock(UUID member) {
        members.lockById(member).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return farms.findByMemberId(member).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "농장을 먼저 만들어주세요."));
    }

    private LocalDate cycle(Instant now) {
        return now.atOffset(ZoneOffset.UTC).toLocalDate();
    }

    private FarmGiftRow load(Farm farm, Instant now) {
        var rows = mapper.findRows(farm.getId());
        return rows.isEmpty() ? new FarmGiftRow(cycle(now), 0, 0, now, null, null, null, null) : rows.getFirst();
    }

    private void save(Farm farm, FarmGiftRow row) {
        mapper.save(farm.getId(), row);
    }

    private State state(Farm farm, FarmGiftRow row, boolean collected) {
        var now = Instant.now();
        boolean visible = row.pending() != null && row.expiresAt().isAfter(now);
        int count = row.cycle().equals(cycle(now)) ? row.count() : 0;
        return new State(visible ? row.pending() : null, visible ? row.position() : null, 50, Math.max(0, DAILY_LIMIT - count), Long.toString(farm.getPoints()), collected, visible ? row.expiresAt() : null, now);
    }

    public State visit(UUID member) {
        var farm = lock(member);
        var now = Instant.now();
        var row = load(farm, now);
        var today = cycle(now);
        boolean newDay = !row.cycle().equals(today);
        int count = newDay ? 0 : row.count(), seconds = row.seconds();
        long gap = Duration.between(row.lastVisit(), now).getSeconds();
        Instant visitedAt = now;
        // No offline catch-up. Multiple windows share one server clock and one member lock.
        if (!newDay && count < DAILY_LIMIT && gap >= 0 && gap <= 90) {
            seconds = Math.min(1800, seconds + (int) Math.min(gap, 30));
            // Carry fractions of a second across visits instead of losing them on every poll.
            if (gap <= 30) visitedAt = row.lastVisit().plusSeconds(gap);
        }
        UUID pending = row.pending();
        Double position = row.position();
        Instant expiresAt = row.expiresAt();
        if (pending != null && !expiresAt.isAfter(now)) {
            pending = null;
            position = null;
            expiresAt = null;
        }
        if (pending == null && count < DAILY_LIMIT && seconds >= 1800) {
            pending = UUID.randomUUID();
            position = 0.15 + random.nextDouble() * 0.7;
            seconds = 0;
            expiresAt = now.plusSeconds(300);
        }
        var next = new FarmGiftRow(today, count, seconds, visitedAt, pending, position, row.lastCollected(), expiresAt);
        save(farm, next);
        return state(farm, next, false);
    }

    public State collect(UUID member, UUID id) {
        var farm = lock(member);
        var now = Instant.now();
        var row = load(farm, now);
        if (id.equals(row.lastCollected())) return state(farm, row, false);
        int count = row.cycle().equals(cycle(now)) ? row.count() : 0;
        if (!id.equals(row.pending()) || row.expiresAt() == null || !row.expiresAt().isAfter(now) || count >= DAILY_LIMIT)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 주웠거나 사라진 선물이에요.");
        farm.earnPoints(50);
        farms.flush();
        // Keep the next appearance anchored to the previous spawn, not to pickup time.
        var next = new FarmGiftRow(cycle(now), count + 1, row.seconds(), row.lastVisit(), null, null, id, null);
        save(farm, next);
        return state(farm, next, true);
    }
}

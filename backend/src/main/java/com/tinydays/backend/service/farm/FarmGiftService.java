package com.tinydays.backend.service.farm;

import com.tinydays.backend.dto.farm.FarmGiftRow;
import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.mapper.farm.FarmGiftMapper;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import java.time.*;
import java.util.UUID;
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
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public FarmGiftService(MemberRepository members, FarmRepository farms, FarmGiftMapper mapper) {
        this(members, farms, mapper, Clock.systemUTC());
    }

    public FarmGiftService(MemberRepository members, FarmRepository farms, FarmGiftMapper mapper, Clock clock) {
        this.members = members;
        this.farms = farms;
        this.mapper = mapper;
        this.clock = clock;
    }

    public record State(UUID giftId, double position, int reward, int remaining, String points, boolean collected,
                        UUID lastCollectedId, Instant serverTime) {}

    private Farm lock(UUID member) {
        members.lockById(member).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return farms.findByMemberId(member).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "농장을 먼저 만들어주세요."));
    }

    private LocalDate cycle(Instant now) {
        // UTC midnight is 09:00 in Korea.
        return now.atOffset(ZoneOffset.UTC).toLocalDate();
    }

    public static UUID giftId(Instant now) {
        return UUID.fromString("00000000-0000-4000-8000-%012x".formatted(now.getEpochSecond() / 3600));
    }

    private FarmGiftRow load(Farm farm, Instant now) {
        var rows = mapper.findRows(farm.getId());
        return rows.isEmpty() ? new FarmGiftRow(cycle(now), 0, null) : rows.getFirst();
    }

    private State state(Farm farm, FarmGiftRow row, boolean collected, Instant now) {
        int count = row.cycle().equals(cycle(now)) ? row.count() : 0;
        var id = giftId(now);
        boolean visible = count < DAILY_LIMIT && !id.equals(row.lastCollected());
        double position = 0.15 + (now.getEpochSecond() / 3600 % 71) / 100.0;
        return new State(visible ? id : null, position, 50, DAILY_LIMIT - count,
                Long.toString(farm.getPoints()), collected, row.lastCollected(), now);
    }

    public State visit(UUID member) {
        var farm = lock(member);
        var now = clock.instant();
        // Reading state never accumulates time or creates pending gifts.
        return state(farm, load(farm, now), false, now);
    }

    public State collect(UUID member, UUID id) {
        var farm = lock(member);
        var now = clock.instant();
        var row = load(farm, now);
        if (!id.equals(giftId(now)))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "다음 시간의 선물로 바뀌었어요.");
        if (id.equals(row.lastCollected())) return state(farm, row, false, now);
        int count = row.cycle().equals(cycle(now)) ? row.count() : 0;
        if (count >= DAILY_LIMIT)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "오늘 선물을 모두 받았어요.");
        farm.earnPoints(50);
        farms.flush();
        var next = new FarmGiftRow(cycle(now), count + 1, id);
        mapper.save(farm.getId(), next);
        return state(farm, next, true, now);
    }
}

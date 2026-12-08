package com.tinydays.backend.service.farm;

import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.animal.FarmAnimal;
import com.tinydays.backend.mapper.farm.*;
import com.tinydays.backend.mapper.animal.*;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.service.animal.AnimalCollectionService;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class AnimalBasketService {
    private final MemberRepository members;
    private final FarmRepository farms;
    private final AnimalBasketMapper mapper;
    private final FarmAnimalRepository owned;
    private final AnimalRepository animals;
    private final AnimalAssetRepository assets;
    private final AnimalCollectionService collection;
    private final Clock clock;
    private static final Duration WAIT = Duration.ofHours(3), INTERVAL = Duration.ofHours(6), CYCLE = Duration.ofHours(9);
    @org.springframework.beans.factory.annotation.Autowired
    public AnimalBasketService(MemberRepository members, FarmRepository farms, AnimalBasketMapper mapper,
            FarmAnimalRepository owned, AnimalRepository animals, AnimalAssetRepository assets, AnimalCollectionService collection) {
        this(members,farms,mapper,owned,animals,assets,collection,Clock.systemUTC());
    }
    public AnimalBasketService(MemberRepository members, FarmRepository farms, AnimalBasketMapper mapper,
            FarmAnimalRepository owned, AnimalRepository animals, AnimalAssetRepository assets, AnimalCollectionService collection, Clock clock) {
        this.members=members; this.farms=farms; this.mapper=mapper; this.owned=owned;
        this.animals=animals; this.assets=assets; this.collection=collection; this.clock=clock;
    }
    public record State(Instant serverTime, Instant arrivalAt, boolean first, List<AnimalBasketMapper.Basket> baskets) {}
    private Farm lock(UUID member) {
        members.lockById(member).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return farms.findByMemberId(member).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,"농장을 먼저 만들어주세요."));
    }
    // A missed drop has a 3h pickup window followed by a 6h wait; drops never accumulate.
    static Instant arrival(AnimalBasketMapper.Schedule schedule, Instant now) {
        if (schedule.first() || now.isBefore(schedule.arrivalAt())) return schedule.arrivalAt();
        long cycles = Duration.between(schedule.arrivalAt(),now).toMillis()/CYCLE.toMillis();
        return schedule.arrivalAt().plus(CYCLE.multipliedBy(cycles));
    }
    public static UUID sourceId(Instant arrival) {
        return UUID.fromString("00000000-0000-4000-8000-%012x".formatted(arrival.toEpochMilli()));
    }
    private State state(Farm farm, Instant now) {
        var schedule=mapper.schedule(farm.getId(),now);
        return new State(now,arrival(schedule,now),schedule.first(),mapper.pending(farm.getId()));
    }
    public State visit(UUID member) { return state(lock(member),clock.instant().truncatedTo(ChronoUnit.MILLIS)); }
    public State collect(UUID member, UUID source) {
        var farm=lock(member); var now=clock.instant().truncatedTo(ChronoUnit.MILLIS);
        if (mapper.collected(farm.getId(),source)) return state(farm,now);
        var schedule=mapper.schedule(farm.getId(),now); var at=arrival(schedule,now);
        if (!source.equals(sourceId(at)) || now.isBefore(at) || (!schedule.first() && !now.isBefore(at.plus(WAIT))))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"지금 받을 수 없는 바구니예요. 농장을 다시 확인해주세요.");
        if (owned.findByFarmId(farm.getId()).size()+mapper.pending(farm.getId()).size() >= farm.getGrade().getAnimalCapacity())
            throw new ResponseStatusException(HttpStatus.CONFLICT,"동물칸이 가득 차서 바구니를 받을 수 없어요. 먼저 빈자리를 마련해주세요.");
        mapper.collect(farm.getId(),source,now,schedule.first()?now:now.plus(WAIT));
        mapper.next(farm.getId(),now.plus(INTERVAL));
        return state(farm,now);
    }
    public State open(UUID member, UUID id) {
        var farm=lock(member); var now=clock.instant().truncatedTo(ChronoUnit.MILLIS);
        if (mapper.wasOpened(farm.getId(),id)) return state(farm,now);
        var basket=mapper.pending(farm.getId()).stream().filter(b -> b.id().equals(id)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"바구니를 찾을 수 없어요."));
        if (now.isBefore(basket.readyAt())) throw new ResponseStatusException(HttpStatus.CONFLICT,"아직 수줍어하고 있어요. 조금만 기다려주세요.");
        if (owned.findByFarmId(farm.getId()).size() >= farm.getGrade().getAnimalCapacity())
            throw new ResponseStatusException(HttpStatus.CONFLICT,"동물칸이 가득 찼어요.");
        var candidates=animals.findByActiveTrueOrderByNameAscCodeAsc().stream().filter(a -> a.getParentAnimalId()==null).toList();
        var withImages=new HashSet<UUID>();
        if (!candidates.isEmpty()) assets.findByAnimalIdIn(candidates.stream().map(a -> a.getId()).toList()).forEach(a -> withImages.add(a.getAnimalId()));
        var eligible=candidates.stream().filter(a -> withImages.contains(a.getId())).toList();
        if (eligible.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,"만날 수 있는 동물을 준비 중이에요. 바구니는 그대로 보관돼요.");
        var animal=eligible.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(eligible.size()));
        owned.saveAndFlush(new FarmAnimal(farm.getId(),animal.getId()));
        collection.register(farm.getId(),animal.getId());
        mapper.opened(farm.getId(),id,now);
        return state(farm,now);
    }
}

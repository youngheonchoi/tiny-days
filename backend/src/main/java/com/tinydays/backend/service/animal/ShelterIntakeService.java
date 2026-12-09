package com.tinydays.backend.service.animal;

import com.tinydays.backend.dto.animal.ShelterIntakeDtos.Entry;
import com.tinydays.backend.dto.animal.ShelterIntakeDtos.ClientState;

import com.tinydays.backend.entity.animal.FarmAnimal;
import com.tinydays.backend.mapper.animal.FarmAnimalRepository;
import com.tinydays.backend.mapper.animal.ShelterIntakeMapper;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;

import java.util.*;
import java.time.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ShelterIntakeService {
    private final ShelterIntakeMapper mapper;
    private final MemberRepository members;
    private final FarmRepository farms;
    private final FarmAnimalRepository owned;
    private final AnimalCollectionService collection;
    private final AnimalCareService care;

    public ShelterIntakeService(ShelterIntakeMapper mapper, MemberRepository members, FarmRepository farms, FarmAnimalRepository owned, AnimalCollectionService collection, AnimalCareService care) {
        this.mapper = mapper;
        this.members = members;
        this.farms = farms;
        this.owned = owned;
        this.collection = collection;
        this.care = care;
    }

    private String reason(String reason) {
        String value = reason == null ? "" : reason.strip();
        if (value.isBlank() || value.length() > 50)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "사유는 1~50자로 입력해주세요.");
        return value;
    }

    public void release(UUID member, UUID id, String reason) {
        String value = reason(reason);
        members.lockById(member).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var farm = farms.findByMemberId(member).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var animal = owned.findById(id).filter(a -> farm.getId().equals(a.getFarmId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (animal.isSheltered()) return;
        if (animal.isWalking(Instant.now())) throw new ResponseStatusException(HttpStatus.CONFLICT,"산책에서 돌아온 뒤 보호소로 보내주세요.");
        if (animal.getWalkEndsAt()!=null) care.list(member);
        animal.shelter();
        mapper.insertIntake(UUID.randomUUID(), id, value);
    }

    public List<Entry> adminList(int page) {
        return queryList(null, true, page, AnimalShelterService.visitDate(Instant.now()));
    }

    public List<Entry> list(UUID memberId, int page) {
        members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var date = AnimalShelterService.visitDate(Instant.now());
        selectDaily(memberId, date);
        return queryList(memberId, false, page, date);
    }

    private List<Entry> queryList(UUID memberId, boolean admin, int page, LocalDate date) {
        return mapper.findEntries(memberId, date, admin, admin ? Math.clamp(page, 0, 100000) * 20 : 0);
    }

    // Callers hold the member lock shared with farm mutations and withdrawal.
    private void selectDaily(UUID memberId, LocalDate date) {
        if (mapper.dayCount(memberId, date) > 0) return;
        var candidates = new ArrayList<>(mapper.candidateIds(java.sql.Timestamp.from(date.atStartOfDay(ZoneOffset.UTC).toInstant())));
        Collections.shuffle(candidates, new java.security.SecureRandom());
        mapper.insertDay(memberId, date);
        int order = 0;
        for (UUID id : candidates.stream().limit(3).toList())
            mapper.insertDailyIntake(memberId, date, id, order++);
    }

    public ClientState state(UUID memberId) {
        members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var farm = farms.findByMemberId(memberId);
        var date = AnimalShelterService.visitDate(Instant.now());
        boolean available = farm.isPresent() && mapper.adoptionCount(farm.get().getId(), date) == 0;
        selectDaily(memberId, date);
        return new ClientState(queryList(memberId, false, 0, date), available, date);
    }

    public ClientState adopt(UUID memberId, UUID intakeId) {
        members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var farm = farms.findByMemberId(memberId).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "농장을 먼저 만들어주세요."));
        var date = AnimalShelterService.visitDate(Instant.now());
        var previous = mapper.findAdoption(farm.getId(), date);
        if (!previous.isEmpty()) {
            if (intakeId.equals(previous.getFirst().get("intake_id"))) return state(memberId);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "새 가족을 기다리는 동물은 하루 한 마리만 데려갈 수 있어요.");
        }
        selectDaily(memberId, date);
        var records = mapper.lockIntake(intakeId);
        if (records.isEmpty() || !Boolean.TRUE.equals(records.getFirst().get("published")) || records.getFirst().get("adopted_dtm") != null
                || mapper.dailyIntakeCount(memberId, date, intakeId) == 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "지금은 데려갈 수 없는 동물이에요. 목록을 다시 확인해주세요.");
        var source = owned.findById((UUID) records.getFirst().get("farm_animal_id")).orElseThrow();
        if (!source.isSheltered() || !mapper.animalActive(source.getAnimalId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "지금은 데려갈 수 없는 동물이에요.");
        int capacity = farm.getGrade().getAnimalCapacity();
        if (owned.findByFarmId(farm.getId()).size() + owned.countPendingBaskets(farm.getId()) >= capacity)
            throw new ResponseStatusException(HttpStatus.CONFLICT, farm.getGrade().getDisplayName() + " 등급은 동물을 " + capacity + "마리까지 보유할 수 있어요. 등급을 올리거나 보호소로 보내 자리를 마련해주세요.");
        var adopted = new FarmAnimal(farm.getId(), source.getAnimalId());
        if (source.getCustomName() != null) adopted.setCustomName(source.getCustomName());
        owned.saveAndFlush(adopted);
        mapper.markAdopted(adopted.getId(), intakeId);
        mapper.insertAdoption(farm.getId(), date, intakeId);
        collection.register(farm.getId(), source.getAnimalId());
        return state(memberId);
    }

    public void moderate(UUID id, String reason, boolean published, long version) {
        int changed = mapper.moderate(reason(reason), published, id, version);
        if (changed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "다른 창에서 변경되었어요. 다시 불러와주세요.");
    }
}

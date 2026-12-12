package com.tinydays.backend.service.animal;

import com.tinydays.backend.entity.animal.Animal;
import com.tinydays.backend.entity.animal.FarmAnimal;
import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.farm.FarmInventoryItem;
import com.tinydays.backend.entity.world.WorldAsset;
import com.tinydays.backend.mapper.animal.AnimalAssetRepository;
import com.tinydays.backend.mapper.animal.AnimalCareMapper;
import com.tinydays.backend.mapper.animal.AnimalWalkMapper;
import com.tinydays.backend.mapper.animal.AnimalRepository;
import com.tinydays.backend.mapper.animal.FarmAnimalRepository;
import com.tinydays.backend.mapper.farm.FarmInventoryRepository;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.mapper.world.WorldAssetRepository;

import java.time.Instant;
import java.util.*;
import java.security.SecureRandom;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class AnimalCareService {
    private static final long FEED_EXPERIENCE = 100;
    private static final long PET_EXPERIENCE = 100;
    private static final long HEAL_EXPERIENCE = 100;
    private final MemberRepository members;
    private final FarmRepository farms;
    private final FarmAnimalRepository owned;
    private final AnimalRepository animals;
    private final AnimalAssetRepository assets;
    private final FarmInventoryRepository inventory;
    private final WorldAssetRepository items;
    private final AnimalShelterService shelter;
    private final AnimalCareMapper mapper;
    private final AnimalCollectionService collection;
    private final AnimalWalkMapper walks;
    private final SecureRandom random = new SecureRandom();

    public AnimalCareService(MemberRepository members, FarmRepository farms, FarmAnimalRepository owned,
                             AnimalRepository animals, AnimalAssetRepository assets, FarmInventoryRepository inventory,
                             WorldAssetRepository items, AnimalShelterService shelter, AnimalCareMapper mapper, AnimalCollectionService collection, AnimalWalkMapper walks) {
        this.members = members;
        this.farms = farms;
        this.owned = owned;
        this.animals = animals;
        this.assets = assets;
        this.inventory = inventory;
        this.items = items;
        this.shelter = shelter;
        this.mapper = mapper;
        this.collection = collection;
        this.walks = walks;
    }

    public record State(UUID id, UUID ownedAnimalId, String name, String description, boolean active, boolean hasImage,
                        int fullness, int health, int intimacy, String bubble, Instant nextPetAt, Instant nextCheckAt,
                        UUID toyItemId, boolean canGrow, boolean evolved, long carePoints, int petGain, boolean canName, Instant serverTime, Instant walkEndsAt) {
    }

    public record Result(List<State> animals, String points, String message) {
    }

    public record ShopItem(UUID id, String name, String description, String type, String price, boolean hasImage,
                           String grade, int intimacyGain, String quantity, String equipped) {
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private Farm lock(UUID memberId) {
        members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return farms.findByMemberId(memberId).orElseThrow(() -> conflict("농장을 먼저 만들어주세요."));
    }

    private FarmAnimal entry(Farm farm, List<FarmAnimal> entries, UUID id) {
        return entries.stream().filter(a -> a.getId().equals(id) && !a.isSheltered() && farm.getId().equals(a.getFarmId())).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "보유한 동물을 찾을 수 없어요."));
    }

    private List<FarmAnimal> advance(Farm farm, Instant now) {
        var entries = owned.findByFarmId(farm.getId());
        entries.forEach(a -> a.advance(now));
        for (var walk : walks.due(farm.getId(), now)) {
            // Caller holds the member lock; stats, inventory and receipt commit together.
            if (walks.complete(walk.id(), now) != 1) continue;
            if (walk.experienceReward() > 0) farm.earnExperience(walk.experienceReward());
            if (walk.rewardItemId() != null) {
                var stock = inventory.findByFarmIdAndWorldAssetId(farm.getId(), walk.rewardItemId());
                if (stock.isPresent()) stock.get().addOne();
                else inventory.saveAndFlush(new FarmInventoryItem(farm.getId(), walk.rewardItemId(), "TOY", 1));
            }
        }
        return entries;
    }

    public record WalkResult(UUID id, String animalName, String placeName, Instant returnsAt, String toyName) {}
    public record WalkState(Instant serverTime, List<AnimalWalkMapper.Place> places, List<State> animals, List<WalkResult> results) {}

    public WalkState walks(UUID memberId) {
        var animals = list(memberId);
        var farm = farms.findByMemberId(memberId);
        var results = farm.map(f -> walks.recent(f.getId()).stream().map(w ->
                new WalkResult(w.id(), w.animalName(), w.placeName(), w.returnsAt(), w.toyName())).toList()).orElse(List.of());
        return new WalkState(Instant.now(), walks.places().stream().filter(AnimalWalkMapper.Place::active).toList(), animals, results);
    }

    public WalkState startWalk(UUID memberId, UUID id, UUID placeId, UUID requestId) {
        var farm = lock(memberId);
        var previous = walks.request(requestId);
        if (previous.isPresent()) {
            var w = previous.get();
            if (!farm.getId().equals(w.farmId()) || !id.equals(w.ownedAnimalId()) || !placeId.equals(w.placeId()))
                throw conflict("이미 사용된 산책 요청이에요.");
            return walks(memberId);
        }
        var now = Instant.now();
        var e = entry(farm, advance(farm, now), id);
        if (e.isWalking(now)) throw conflict("이미 산책 중이에요.");
        if (e.getHealth()!=100 || e.getFullness()<30) throw conflict("건강 100%, 포만감 30% 이상일 때 산책할 수 있어요.");
        var place = walks.place(placeId);
        if (!place.active()) throw conflict("지금은 산책할 수 없는 장소예요.");
        var rewards = walks.rewards(placeId).stream().filter(AnimalWalkMapper.Reward::active).toList();
        UUID toy = null;
        if (!rewards.isEmpty() && random.nextInt(100) < place.dropChance()) {
            long roll = random.nextLong(rewards.stream().mapToLong(AnimalWalkMapper.Reward::weight).sum());
            for (var reward : rewards) { roll -= reward.weight(); if (roll < 0) { toy=reward.itemId(); break; } }
        }
        e.startWalk(now,place.fullnessCost(),place.intimacyGain(),place.durationMinutes());
        walks.start(requestId, farm.getId(), id, placeId, toy, now, e.getWalkEndsAt(), place.experienceReward());
        owned.flush();
        return walks(memberId);
    }

    public WalkState returnWalk(UUID memberId, UUID id, Instant expectedEnd) {
        var farm = lock(memberId);
        var now = Instant.now();
        var e = entry(farm, advance(farm, now), id);
        // A retry for an earlier walk must never recall a newly started walk.
        if (e.isWalking(now) && e.getWalkEndsAt().toEpochMilli() == expectedEnd.toEpochMilli()) {
            if (walks.returnEarly(farm.getId(), id, now) != 1) throw conflict("산책 상태를 다시 확인해주세요.");
            e.returnEarly(now);
            owned.flush();
        }
        return walks(memberId);
    }

    public List<State> list(UUID memberId) {
        // Listing before a farm is created remains an empty list.
        members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var farm = farms.findByMemberId(memberId);
        if (farm.isEmpty()) return List.of();
        var now = Instant.now();
        return states(advance(farm.get(), now), now);
    }

    private List<Animal> candidates(Animal animal) {
        if (animal.getParentAnimalId() != null) return List.of();
        var children = animals.findByParentAnimalIdOrderByCodeAsc(animal.getId()).stream()
                .filter(a -> a.isActive() && a.getEvolutionWeight() > 0).toList();
        return children.stream().anyMatch(a -> assets.findByAnimalIdOrderByGrowthStageAscActionAsc(a.getId()).isEmpty()) ? List.of() : children;
    }

    private boolean validCandidates(List<Animal> children) {
        return !children.isEmpty() && children.stream().mapToLong(Animal::getEvolutionWeight).sum() >= 10000;
    }

    private Animal root(Animal animal) {
        return animal.getParentAnimalId() == null ? animal : animals.findById(animal.getParentAnimalId()).orElseThrow();
    }

    private int toyGain(UUID id) {
        if (id == null) return 1;
        var item = items.findById(id);
        if (item.isEmpty() || !item.get().isActive()) return 1;
        return mapper.toyIntimacyGain(id);
    }

    private List<State> states(List<FarmAnimal> ownedEntries, Instant now) {
        var entries = new HashMap<UUID, FarmAnimal>();
        ownedEntries.forEach(a -> entries.put(a.getId(), a));
        return shelter.describeOwned(ownedEntries).stream().map(a -> {
            var e = entries.get(a.ownedAnimalId());
            var animal = animals.findById(e.getAnimalId()).orElseThrow();
            boolean grow = !e.isWalking(now) && e.getFullness() == 100 && e.getHealth() == 100 && e.getIntimacy() == 100 && validCandidates(candidates(animal));
            String bubble = e.isWalking(now) ? null : e.getHealth() < 100 ? "HEALTH" : e.getFullness() < 100 ? "HUNGER" : e.petReady(now) ? "PET" : grow ? "GROW" : null;
            return new State(a.id(), a.ownedAnimalId(), a.name(), a.description(), a.active(), a.hasImage(),
                    e.getFullness(), e.getHealth(), e.getIntimacy(), bubble, e.getPettedAt() == null ? null : e.getPettedAt().plusSeconds(3600),
                    e.getCheckedAt().plusSeconds(3600), e.getToyItemId(), grow, animal.getParentAnimalId() != null, root(animal).getCarePoints(), toyGain(e.getToyItemId()), e.getCustomName() == null, now, e.getWalkEndsAt());
        }).toList();
    }

    public Result nameAnimal(UUID memberId, UUID id, String name) {
        var farm = lock(memberId);
        var now = Instant.now();
        var entries = advance(farm, now);
        var animal = entry(farm, entries, id);
        if (animal.isWalking(now)) throw conflict("산책에서 돌아온 뒤 이름을 지어주세요.");
        if (animal.getCustomName() != null) throw conflict("이미 이름을 지은 동물이에요.");
        String value = name == null ? "" : name.strip();
        if (value.isEmpty() || value.length() > 10 || value.codePoints().allMatch(Character::isSpaceChar)
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "동물 이름은 1~10자로 입력해주세요.");
        }
        animal.setCustomName(value);
        return new Result(states(entries, now), Long.toString(farm.getPoints()), "동물 이름을 저장했어요.");
    }

    public Result act(UUID memberId, UUID id, String action, UUID itemId) {
        var farm = lock(memberId);
        var now = Instant.now();
        var entries = advance(farm, now);
        var e = entry(farm, entries, id);
        if (e.isWalking(now)) throw conflict("산책에서 돌아온 뒤 돌봐주세요.");
        var animal = animals.findById(e.getAnimalId()).orElseThrow();
        String message;
        switch (action) {
            case "feed" -> {
                if (e.getFullness() == 100) throw conflict("이미 배가 불러요.");
                e.feed();
                reward(farm, animal);
                farm.earnExperience(FEED_EXPERIENCE);
                message = "먹이를 먹었어요. 포만감이 100%가 되었어요.";
            }
            case "pet" -> {
                // Higher-priority sickness/hunger bubbles hide the pet request.
                // Ordinary petting must not consume that request's cooldown or grant rewards.
                boolean requested = e.getHealth() == 100 && e.getFullness() == 100 && e.petReady(now);
                int gain = requested ? e.pet(now, toyGain(e.getToyItemId())) : 0;
                if (requested) {
                    reward(farm, animal);
                    farm.earnExperience(PET_EXPERIENCE);
                }
                if (gain > 0) message = "쓰다듬었어요. 친밀도 +" + gain + "%!";
                else if (!requested) message = "쓰다듬었어요. 하트 말풍선이 있을 때 돌봄 보상을 받아요.";
                else message = "쓰다듬었어요. 친밀도는 가득 찼지만 포인트와 경험치를 받았어요.";
            }
            case "heal" -> {
                if (e.getHealth() == 100) throw conflict("이미 건강해요.");
                if (farm.getPoints() < 100) throw conflict("치료에 필요한 100포인트가 부족해요.");
                farm.spendPoints(100);
                e.heal();
                farm.earnExperience(HEAL_EXPERIENCE);
                message = "치료를 마쳤어요. 건강이 100%가 되었어요.";
            }
            case "toy" -> {
                if (itemId != null) {
                    items.findById(itemId).filter(i -> i.isActive() && i.getType().equals("TOY")).orElseThrow(() -> conflict("장착 가능한 장난감이 아니에요."));
                    var stock = inventory.findByFarmIdAndWorldAssetId(farm.getId(), itemId).orElseThrow(() -> conflict("보유한 장난감만 장착할 수 있어요."));
                    long used = entries.stream().filter(a -> !a.getId().equals(id) && itemId.equals(a.getToyItemId())).count();
                    if (used >= stock.getQuantity()) throw conflict("다른 동물이 사용 중인 장난감이에요.");
                }
                e.equipToy(itemId);
                message = itemId == null ? "장난감을 해제했어요." : "장난감을 장착했어요.";
            }
            case "grow" -> {
                var children = candidates(animal);
                if (e.getFullness() != 100 || e.getHealth() != 100 || e.getIntimacy() != 100 || !validCandidates(children))
                    throw conflict("지금은 성장할 수 없어요. 상태와 성장 후보를 확인해주세요.");
                Animal selected = pickCandidate(children, random.nextLong(children.stream().mapToLong(Animal::getEvolutionWeight).sum()));
                mapper.insertEvolution(UUID.randomUUID(), id, animal.getId(), selected.getId());
                collection.register(farm.getId(), animal.getId());
                collection.register(farm.getId(), selected.getId());
                e.evolve(selected.getId());
                message = selected.getName() + "(으)로 성장했어요!";
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "알 수 없는 돌봄 행동이에요.");
        }
        owned.flush();
        inventory.flush();
        farms.flush();
        return new Result(states(entries, now), Long.toString(farm.getPoints()), message);
    }

    private void reward(Farm farm, Animal animal) {
        long points = root(animal).getCarePoints();
        if (points > 0) farm.earnPoints(points);
    }

    static Animal pickCandidate(List<Animal> children, long roll) {
        long total = children.stream().mapToLong(Animal::getEvolutionWeight).sum();
        if (total < 10000 || roll < 0 || roll >= total || children.stream().anyMatch(a -> a.getEvolutionWeight() < 0))
            throw new IllegalArgumentException("Invalid evolution probabilities");
        for (var child : children) {
            roll -= child.getEvolutionWeight();
            if (roll < 0) return child;
        }
        throw new IllegalArgumentException("No evolution candidate");
    }

    public List<ShopItem> shop(UUID memberId) {
        return catalog(memberId, false);
    }

    public List<ShopItem> equipment(UUID memberId) {
        return catalog(memberId, true);
    }

    private List<ShopItem> catalog(UUID memberId, boolean equipment) {
        members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var selected = farms.findByMemberId(memberId);
        if (selected.isEmpty()) return List.of();
        var farm = selected.get();
        var stock = new HashMap<UUID, Long>();
        inventory.findAllByFarmId(farm.getId()).forEach(i -> stock.put(i.getWorldAssetId(), i.getQuantity()));
        var equipped = new HashMap<UUID, Long>();
        owned.findByFarmId(farm.getId()).stream().filter(a -> a.getToyItemId() != null).forEach(a -> equipped.merge(a.getToyItemId(), 1L, Long::sum));
        return items.findAll().stream().filter(WorldAsset::isActive)
                .filter(i -> !i.getType().equals("TOY") || (equipment && stock.getOrDefault(i.getId(),0L)>0))
                .sorted(Comparator.comparing(WorldAsset::getType).thenComparing(WorldAsset::getCode)).map(i -> {
                    String grade = "";
                    int gain = 0;
                    if (i.getType().equals("TOY")) {
                        var def = mapper.toyDefinition(i.getId());
                        grade = (String) def.get("grade");
                        gain = ((Number) def.get("intimacy_gain")).intValue();
                    }
                    return new ShopItem(i.getId(), i.getName(), i.getDescription(), i.getType(), Long.toString(i.getPrice()), i.getObjectKey() != null,
                            grade, gain, Long.toString(stock.getOrDefault(i.getId(), 0L)), Long.toString(equipped.getOrDefault(i.getId(), 0L)));
                }).toList();
    }

    public WorldAsset shopImage(UUID id) {
        return items.findById(id).filter(i -> i.isActive() && i.getObjectKey() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "아이템 이미지가 없어요."));
    }

    public List<ShopItem> buy(UUID memberId, UUID itemId, UUID requestId) {
        var farm = lock(memberId);
        var selected = items.findById(itemId).filter(WorldAsset::isActive)
                .orElseThrow(() -> conflict("구입할 수 없는 아이템이에요."));
        if (selected.getType().equals("TOY")) throw conflict("장난감은 산책에서 발견할 수 있어요.");
        var previous = mapper.findPurchase(requestId);
        if (!previous.isEmpty()) {
            if (!farm.getId().equals(previous.getFirst().get("farm_id")) || !itemId.equals(previous.getFirst().get("item_id")))
                throw conflict("이미 사용된 구매 요청이에요.");
            return shop(memberId);
        }
        var item = items.findById(itemId).filter(WorldAsset::isActive)
                .orElseThrow(() -> conflict("구입할 수 없는 아이템이에요."));
        var stock = inventory.findByFarmIdAndWorldAssetId(farm.getId(), itemId);
        if (item.getType().equals("MAP_TILE") && stock.isPresent()) throw conflict("이미 보유한 바닥이에요.");
        if (farm.getPoints() < item.getPrice()) throw conflict("포인트가 부족해요.");
        if (item.getPrice() > 0) farm.spendPoints(item.getPrice());
        if (stock.isPresent()) stock.get().addOne();
        else inventory.save(new FarmInventoryItem(farm.getId(), itemId, item.getType(), 1));
        mapper.insertPurchase(requestId, farm.getId(), itemId);
        inventory.flush();
        farms.flush();
        return shop(memberId);
    }
}

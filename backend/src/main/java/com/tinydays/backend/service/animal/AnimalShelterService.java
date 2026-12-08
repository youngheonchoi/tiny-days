package com.tinydays.backend.service.animal;

import com.tinydays.backend.entity.animal.Animal;
import com.tinydays.backend.entity.animal.AnimalAsset;
import com.tinydays.backend.entity.animal.FarmAnimal;
import com.tinydays.backend.mapper.animal.AnimalAssetRepository;
import com.tinydays.backend.mapper.animal.AnimalRepository;
import com.tinydays.backend.mapper.animal.AnimalShelterMapper;
import com.tinydays.backend.mapper.animal.FarmAnimalRepository;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.storage.AnimalAssetStorage;
import com.tinydays.backend.storage.StorageException;

import java.util.*;
import java.time.*;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional(readOnly = true)
public class AnimalShelterService {
    private final AnimalRepository animals;
    private final AnimalAssetRepository assets;
    private final AnimalAssetStorage storage;
    private final FarmRepository farms;
    private final MemberRepository members;
    private final FarmAnimalRepository owned;
    private final AnimalCollectionService collection;
    private final AnimalShelterMapper mapper;
    private final DailyShelterVisitorService daily;
    private final JsonMapper json = JsonMapper.builder().build();

    public AnimalShelterService(AnimalRepository animals, AnimalAssetRepository assets, AnimalAssetStorage storage,
                                FarmRepository farms, MemberRepository members, FarmAnimalRepository owned, AnimalCollectionService collection, AnimalShelterMapper mapper, DailyShelterVisitorService daily) {
        this.animals = animals;
        this.assets = assets;
        this.storage = storage;
        this.farms = farms;
        this.members = members;
        this.owned = owned;
        this.collection = collection;
        this.mapper = mapper;
        this.daily = daily;
    }

    public record Visitor(UUID id, String name, String description, boolean active, boolean hasImage, boolean owned) {
    }

    public record Owned(UUID id, UUID ownedAnimalId, String name, String description, boolean active,
                        boolean hasImage) {
    }

    public record Clip(int startFrame, int frameCount, int fps, boolean loop) {
    }

    public record Preview(String imageDataUrl, int imageWidth, int frameWidth, int frameHeight, int frameCount, int fps,
                          int startFrame, Map<String, Clip> animations) {
    }

    @Transactional
    public List<Visitor> list(UUID memberId) {
        var visitDate = visitDate(Instant.now());
        var registered = daily.visitors(memberId, visitDate);
        if (registered.isEmpty()) return List.of();
        var withImages = new HashSet<UUID>();
        assets.findByAnimalIdIn(registered.stream().map(Animal::getId).toList()).forEach(a -> withImages.add(a.getAnimalId()));
        var adopted = new HashSet<UUID>();
        farms.findByMemberId(memberId).ifPresent(farm -> adopted.addAll(mapper.adoptedAnimalIds(farm.getId(), visitDate)));
        return registered.stream().map(a -> new Visitor(a.getId(), a.getName(), a.getDescription(), true, withImages.contains(a.getId()), adopted.contains(a.getId()))).toList();
    }

    public Preview preview(UUID animalId) {
        animals.findById(animalId).filter(a -> a.isActive() && a.getParentAnimalId() == null).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "이용 가능한 동물을 찾을 수 없어요."));
        return previewAsset(animalId);
    }

    public List<Owned> ownedList(UUID memberId) {
        var farm = farms.findByMemberId(memberId);
        if (farm.isEmpty()) return List.of();
        return describeOwned(owned.findByFarmId(farm.get().getId()));
    }

    // Only accepts entries already scoped to the caller's farm within this request.
    List<Owned> describeOwned(List<FarmAnimal> entries) {
        if (entries.isEmpty()) return List.of();
        var ids = entries.stream().map(FarmAnimal::getAnimalId).distinct().toList();
        var byAnimal = new HashMap<UUID, Animal>();
        animals.findAllById(ids).forEach(a -> byAnimal.put(a.getId(), a));
        var withImages = new HashSet<UUID>();
        assets.findByAnimalIdIn(ids).forEach(asset -> withImages.add(asset.getAnimalId()));
        return entries.stream().map(entry -> {
            var animal = byAnimal.get(entry.getAnimalId());
            String name = Objects.requireNonNullElse(entry.getCustomName(), animal.getName());
            return new Owned(animal.getId(), entry.getId(), name, animal.getDescription(), animal.isActive(), withImages.contains(animal.getId()));
        }).sorted(Comparator.comparing(Owned::name).thenComparing(Owned::id)).toList();
    }

    @Transactional
    public List<Owned> adopt(UUID memberId, UUID animalId) {
        members.lockById(memberId).filter(member -> member.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var farm = farms.findByMemberId(memberId).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "농장을 먼저 만들어주세요."));
        animals.findById(animalId).filter(a -> a.isActive() && a.getParentAnimalId() == null).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "현재 데려갈 수 없는 동물이에요."));
        var date = visitDate(Instant.now());
        if (daily.visitors(memberId, date).stream().noneMatch(a -> a.getId().equals(animalId)))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "오늘 방문한 동물만 데려갈 수 있어요. 목록을 다시 확인해주세요.");
        int adopted = mapper.adoptionCount(farm.getId(), animalId, date);
        if (adopted == 0) {
            int capacity = farm.getGrade().getAnimalCapacity();
            if (owned.findByFarmId(farm.getId()).size() >= capacity)
                throw new ResponseStatusException(HttpStatus.CONFLICT, farm.getGrade().getDisplayName() + " 등급은 동물을 " + capacity + "마리까지 보유할 수 있어요. 등급을 올리거나 보호소로 보내 자리를 마련해주세요.");
            owned.saveAndFlush(new FarmAnimal(farm.getId(), animalId));
            mapper.insertAdoption(farm.getId(), animalId, date);
        }
        collection.register(farm.getId(), animalId);
        return ownedList(memberId);
    }

    static LocalDate visitDate(Instant now) {
        return now.atZone(ZoneId.of("Asia/Seoul")).minusHours(9).toLocalDate();
    }

    public Preview ownedPreview(UUID memberId, UUID ownedId) {
        var farm = farms.findByMemberId(memberId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var entry = owned.findById(ownedId).filter(animal -> !animal.isSheltered() && animal.getFarmId().equals(farm.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "보유한 동물을 찾을 수 없어요."));
        return previewAsset(entry.getAnimalId());
    }

    public Preview collectionPreview(UUID animalId) {
        animals.findById(animalId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return previewAsset(animalId);
    }

    private Preview previewAsset(UUID animalId) {
        var asset = assets.findByAnimalIdOrderByGrowthStageAscActionAsc(animalId).stream()
                .min(AnimalAsset.DISPLAY_ORDER)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "등록된 동물 이미지가 없어요."));
        int start = 0, count = asset.getFrameCount(), fps = asset.getFps();
        var animations = new LinkedHashMap<String, Clip>();
        if (asset.getAnimationJson() != null) {
            var layout = json.readTree(asset.getAnimationJson());
            var standing = layout.path("standing");
            int columns = asset.getImageWidth() / asset.getFrameWidth();
            start = standing.path("row").asInt() * columns + standing.path("startColumn").asInt();
            for (String action : List.of("WALK_RIGHT", "WALK_LEFT", "EAT_RIGHT", "EAT_LEFT")) {
                var clip = layout.path("animations").path(action);
                animations.put(action, new Clip(clip.path("row").asInt() * columns + clip.path("startColumn").asInt(),
                        clip.path("frameCount").asInt(), clip.path("fps").asInt(), clip.path("loop").asBoolean()));
            }
            count = 1;
            fps = 1;
        }
        try {
            return new Preview("data:image/png;base64," + Base64.getEncoder().encodeToString(storage.read(asset.getObjectKey())),
                    asset.getImageWidth(), asset.getFrameWidth(), asset.getFrameHeight(), count, fps, start, animations);
        } catch (StorageException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "동물 이미지를 불러오지 못했어요.");
        }
    }
}

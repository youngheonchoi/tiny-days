package com.tinydays.backend.service.animal;

import com.tinydays.backend.entity.animal.Animal;
import com.tinydays.backend.entity.animal.AnimalAction;
import com.tinydays.backend.entity.animal.AnimalAsset;
import com.tinydays.backend.mapper.animal.AnimalAssetRepository;
import com.tinydays.backend.mapper.animal.AnimalRepository;
import com.tinydays.backend.mapper.animal.FarmAnimalRepository;
import com.tinydays.backend.storage.AnimalAssetStorage;
import com.tinydays.backend.storage.PngSpriteValidator;
import com.tinydays.backend.util.animal.AnimalAnimationJson;
import com.tinydays.backend.util.animal.FormValues;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
@Transactional(readOnly = true)
public class AnimalService {
    private static final Logger log = LoggerFactory.getLogger(AnimalService.class);
    private final AnimalRepository animals;
    private final AnimalAssetRepository assets;
    private final AnimalAssetStorage storage;
    private final PngSpriteValidator validator;
    private final AnimalAnimationJson animationJson;
    private final FarmAnimalRepository ownedAnimals;

    public AnimalService(AnimalRepository animals, AnimalAssetRepository assets, AnimalAssetStorage storage, PngSpriteValidator validator, AnimalAnimationJson animationJson, FarmAnimalRepository ownedAnimals) {
        this.animals = animals;
        this.assets = assets;
        this.storage = storage;
        this.validator = validator;
        this.animationJson = animationJson;
        this.ownedAnimals = ownedAnimals;
    }

    public Animal get(UUID id) {
        return animals.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public AnimalAsset getAsset(UUID id) {
        return assets.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<AnimalAsset> listAssets(UUID id) {
        get(id);
        return assets.findByAnimalIdOrderByGrowthStageAscActionAsc(id).stream().sorted(AnimalAsset.DISPLAY_ORDER).toList();
    }

    public List<Animal> children(UUID id) {
        return animals.findByParentAnimalIdOrderByCodeAsc(id);
    }

    public boolean growthReady(UUID id) {
        var eligible = children(id).stream().filter(a -> a.isActive() && a.getEvolutionWeight() > 0).toList();
        return !eligible.isEmpty() && eligible.stream().allMatch(a -> !listAssets(a.getId()).isEmpty()) && eligible.stream().mapToLong(Animal::getEvolutionWeight).sum() >= 10000;
    }

    private int weight(Map<String, String> form, int fallback) {
        if (!form.containsKey("probability")) return fallback;
        try {
            int value = new java.math.BigDecimal(form.get("probability")).movePointRight(2).intValueExact();
            if (value >= 0 && value <= 10000) return value;
        } catch (RuntimeException ignored) {
        }
        throw new IllegalArgumentException("성장 확률은 0~100%, 소수 둘째 자리까지 입력해주세요.");
    }

    @Transactional
    public UUID createChild(UUID parentId, Map<String, String> form) {
        var parent = animals.lockById(parentId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (parent.getParentAnimalId() != null) throw new IllegalArgumentException("기본 동물 아래에만 성장 동물을 등록할 수 있습니다.");
        int chance = weight(form, 0);
        UUID id = create(form);
        var child = get(id);
        child.configureEvolution(parentId, chance);
        animals.flush();
        return id;
    }

    @Transactional
    public UUID create(Map<String, String> form) {
        String code = FormValues.text(form, "code", "동물 코드", 2, 50).toLowerCase(Locale.ROOT);
        if (!code.matches("[a-z][a-z0-9_-]{1,49}"))
            throw new IllegalArgumentException("동물 코드는 영문 소문자로 시작하고 영문·숫자·밑줄·하이픈만 사용할 수 있습니다.");
        if (animals.existsByCode(code)) throw new IllegalArgumentException("이미 사용 중인 동물 코드입니다.");
        var animal = new Animal(code, FormValues.text(form, "name", "이름", 1, 80),
                FormValues.text(form, "description", "설명", 0, 1000), "true".equals(form.get("active")));
        animal.configureCare(FormValues.number(formWithDefault(form, "carePoints", "0"), "carePoints", "돌봄 보상", 0, 1000000));
        return animals.saveAndFlush(animal).getId();
    }

    private Map<String, String> formWithDefault(Map<String, String> form, String key, String value) {
        var copy = new HashMap<>(form);
        copy.putIfAbsent(key, value);
        return copy;
    }

    @Transactional
    public void update(UUID id, Map<String, String> form) {
        var animal = get(id);
        long version;
        try {
            version = Long.parseLong(form.getOrDefault("version", ""));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("화면을 새로고침한 뒤 다시 저장해주세요.");
        }
        if (animal.getVersion() != version) throw new IllegalArgumentException("다른 창에서 변경된 동물입니다. 새로고침한 뒤 다시 저장해주세요.");
        animal.update(FormValues.text(form, "name", "이름", 1, 80), FormValues.text(form, "description", "설명", 0, 1000), "true".equals(form.get("active")));
        if (animal.getParentAnimalId() == null)
            animal.configureCare(FormValues.number(formWithDefault(form, "carePoints", Long.toString(animal.getCarePoints())), "carePoints", "돌봄 보상", 0, 1000000));
        else animal.configureEvolution(animal.getParentAnimalId(), weight(form, animal.getEvolutionWeight()));
        animals.flush();
    }

    @Transactional
    public void upload(UUID animalId, Map<String, String> form, MultipartFile file) {
        get(animalId);
        AnimalAction action;
        try {
            action = AnimalAction.valueOf(form.getOrDefault("action", ""));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("올바른 행동을 선택해주세요.");
        }
        if (action == AnimalAction.SHEET) throw new IllegalArgumentException("통합 시트는 PNG + JSON 업로드를 사용해주세요.");
        int fw = FormValues.number(form, "frameWidth", "프레임 너비", 1, 2048);
        int fh = FormValues.number(form, "frameHeight", "프레임 높이", 1, 2048);
        int count = FormValues.number(form, "frameCount", "프레임 수", 1, 256);
        int fps = FormValues.number(form, "fps", "FPS", 1, 30);
        var image = validator.validate(file, fw, fh, count);
        storeAsset(animalId, action, image, fw, fh, count, fps, null);
    }

    @Transactional
    public void uploadSheet(UUID animalId, Map<String, String> form, MultipartFile file, MultipartFile json) {
        get(animalId);
        var layout = animationJson.parse(json, file);
        var image = validator.validate(file, layout.width(), layout.height(), 1);
        layout.validateImage((int) image.get("width"), (int) image.get("height"));
        storeAsset(animalId, AnimalAction.SHEET, image, layout.width(), layout.height(), 1, 1, layout.json());
    }

    private void storeAsset(UUID animalId, AnimalAction action, Map<String, Object> image,
                            int fw, int fh, int count, int fps, String json) {
        animals.lockById(animalId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        // Re-upload replaces the common sheet, including a sheet originally registered under a later stage.
        var asset = assets.findByAnimalIdOrderByGrowthStageAscActionAsc(animalId).stream()
                .filter(a -> a.getAction() == action).min(AnimalAsset.DISPLAY_ORDER)
                .orElseGet(() -> new AnimalAsset(animalId, 1, action));
        String oldKey = asset.getObjectKey();
        String key = "animals/" + animalId + "/" + UUID.randomUUID() + ".png";
        byte[] bytes = (byte[]) image.get("bytes");
        // Register cleanup before uploading: a failed upload can still have stored an object.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) cleanup(key);
            }

            @Override
            public void afterCommit() {
                if (oldKey != null) cleanup(oldKey);
            }
        });
        storage.upload(key, bytes);
        asset.replace(key, (int) image.get("width"), (int) image.get("height"), fw, fh, count, fps, bytes.length);
        asset.setAnimationJson(json);
        assets.saveAndFlush(asset);
    }

    @Transactional
    public void deleteAsset(UUID animalId, UUID assetId) {
        var asset = getAsset(assetId);
        if (!asset.getAnimalId().equals(animalId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        assets.delete(asset);
        assets.flush();
        deleteAfterCommit(List.of(asset.getObjectKey()));
    }

    @Transactional
    public void deleteAnimal(UUID id) {
        var animal = get(id);
        if (animals.existsByParentAnimalId(id)) throw new IllegalArgumentException("성장 동물이 연결된 기본 동물은 삭제할 수 없습니다.");
        if (ownedAnimals.existsByAnimalId(id))
            throw new IllegalArgumentException("사용자가 보유한 동물은 삭제할 수 없습니다. 사용 설정을 해제해주세요.");
        var files = assets.findByAnimalIdOrderByGrowthStageAscActionAsc(id);
        assets.deleteAll(files);
        assets.flush();
        animals.delete(animal);
        animals.flush();
        deleteAfterCommit(files.stream().map(AnimalAsset::getObjectKey).toList());
    }

    private void deleteAfterCommit(List<String> keys) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                keys.forEach(AnimalService.this::cleanup);
            }
        });
    }

    private void cleanup(String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException exception) {
            log.warn("동물 에셋 파일 정리가 필요합니다. objectKey={}", key);
        }
    }
}

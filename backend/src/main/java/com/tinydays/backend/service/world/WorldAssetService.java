package com.tinydays.backend.service.world;

import com.tinydays.backend.entity.world.WorldAsset;
import com.tinydays.backend.mapper.world.WorldAssetMapper;
import com.tinydays.backend.mapper.world.WorldAssetRepository;
import com.tinydays.backend.storage.AnimalAssetStorage;
import com.tinydays.backend.storage.PngSpriteValidator;
import com.tinydays.backend.util.animal.FormValues;

import org.slf4j.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
@Transactional(readOnly = true)
public class WorldAssetService {
    private static final Logger log = LoggerFactory.getLogger(WorldAssetService.class);
    private final WorldAssetMapper mapper;
    private final WorldAssetRepository repository;
    private final AnimalAssetStorage storage;
    private final PngSpriteValidator validator;
    private final com.tinydays.backend.mapper.farm.FarmInventoryRepository inventory;
    private final com.tinydays.backend.mapper.coupon.CouponMapper coupons;

    public WorldAssetService(WorldAssetRepository repository, AnimalAssetStorage storage, PngSpriteValidator validator, com.tinydays.backend.mapper.farm.FarmInventoryRepository inventory, WorldAssetMapper mapper,
                             com.tinydays.backend.mapper.coupon.CouponMapper coupons) {
        this.repository = repository;
        this.storage = storage;
        this.validator = validator;
        this.inventory = inventory;
        this.mapper = mapper;
        this.coupons = coupons;
    }

    public static String typeFor(String section) {
        return switch (section) {
            case "structures" -> "STRUCTURE";
            case "maps" -> "MAP_TILE";
            case "toys" -> "TOY";
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
    }

    public WorldAsset get(String section, UUID id) {
        String type = typeFor(section);
        return repository.findById(id).filter(asset -> asset.getType().equals(type))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @Transactional
    public UUID create(String section, Map<String, String> form) {
        String type = typeFor(section);
        String code = FormValues.text(form, "code", "코드", 2, 50).toLowerCase(Locale.ROOT);
        if (!code.matches("[a-z][a-z0-9_-]{1,49}"))
            throw new IllegalArgumentException("코드는 영문 소문자로 시작하고 영문·숫자·밑줄·하이픈만 사용할 수 있습니다.");
        if (repository.existsByTypeAndCode(type, code)) throw new IllegalArgumentException("이미 사용 중인 코드입니다.");
        var asset = new WorldAsset(type, code, FormValues.text(form, "name", "이름", 1, 80),
                FormValues.text(form, "description", "설명", 0, 1000), "true".equals(form.get("active")));
        configurePrice(asset, form);
        selectDefault(asset, "maps".equals(section) && "true".equals(form.get("defaultTile")));
        repository.saveAndFlush(asset);
        mapper.insertDetail(type, asset.getId());
        configureToy(asset, form);
        return asset.getId();
    }

    private void selectDefault(WorldAsset asset, boolean selected) {
        if (selected) {
            repository.findByDefaultTileTrue().filter(previous -> !previous.getId().equals(asset.getId())).ifPresent(previous -> {
                previous.setDefaultTile(false);
                repository.flush();
            });
        }
        asset.setDefaultTile(selected);
    }

    private void checkVersion(WorldAsset asset, Map<String, String> form) {
        try {
            if (asset.getVersion() == Long.parseLong(form.getOrDefault("version", ""))) return;
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException("다른 창에서 변경되었거나 화면이 오래되었습니다. 새로고침한 뒤 다시 저장해주세요.");
    }

    @Transactional
    public void update(String section, UUID id, Map<String, String> form) {
        var asset = get(section, id);
        checkVersion(asset, form);
        asset.update(FormValues.text(form, "name", "이름", 1, 80), FormValues.text(form, "description", "설명", 0, 1000), "true".equals(form.get("active")));
        configurePrice(asset, form);
        configureToy(asset, form);
        selectDefault(asset, "maps".equals(section) && "true".equals(form.get("defaultTile")));
        repository.flush();
    }

    private void configurePrice(WorldAsset asset, Map<String, String> form) {
        if (asset.getType().equals("TOY")) { asset.setPrice(0); return; }
        var copy = new HashMap<>(form);
        copy.putIfAbsent("price", Long.toString(asset.getPrice()));
        asset.setPrice(FormValues.number(copy, "price", "가격", 0, 1000000));
    }

    private void configureToy(WorldAsset asset, Map<String, String> form) {
        if (!asset.getType().equals("TOY")) return;
        var copy = new HashMap<>(form);
        copy.putIfAbsent("grade", "일반");
        copy.putIfAbsent("intimacyGain", "1");
        String grade = FormValues.text(copy, "grade", "등급", 1, 30);
        if (!List.of("일반", "특별", "희귀", "명품").contains(grade))
            throw new IllegalArgumentException("등급은 일반, 특별, 희귀, 명품 중 선택해주세요.");
        int gain = FormValues.number(copy, "intimacyGain", "친밀도 증가량", 1, 100);
        mapper.updateToy(grade, gain, asset.getId());
    }

    public Map<String, String> toyDefinition(WorldAsset asset) {
        if (!asset.getType().equals("TOY")) return Map.of("grade", "일반", "intimacyGain", "1");
        var row = mapper.toyDefinition(asset.getId());
        return Map.of("grade", row.get("grade").toString(), "intimacyGain", row.get("intimacy_gain").toString());
    }

    @Transactional
    public void upload(String section, UUID id, Map<String, String> form, MultipartFile file) {
        var asset = get(section, id);
        checkVersion(asset, form);
        int fw = FormValues.number(form, "frameWidth", "프레임 너비", 1, 2048);
        int fh = FormValues.number(form, "frameHeight", "프레임 높이", 1, 2048);
        int count = FormValues.number(form, "frameCount", "프레임 수", 1, 256);
        int fps = FormValues.number(form, "fps", "FPS", 1, 30);
        var image = validator.validate(file, fw, fh, count);
        String oldKey = asset.getObjectKey();
        String key = "world/" + asset.getType().toLowerCase(Locale.ROOT) + "/" + id + "/" + UUID.randomUUID() + ".png";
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
        byte[] bytes = (byte[]) image.get("bytes");
        storage.upload(key, bytes);
        asset.replace(key, (int) image.get("width"), (int) image.get("height"), fw, fh, count, fps, bytes.length);
        repository.flush();
    }

    @Transactional
    public void delete(String section, UUID id) {
        var asset = get(section, id);
        if (coupons.usesItem(id)) throw new IllegalArgumentException("쿠폰 보상으로 등록된 아이템은 삭제할 수 없습니다. 사용 여부를 변경해주세요.");
        if (inventory.existsByWorldAssetId(id))
            throw new IllegalArgumentException("사용자가 보유한 타일은 삭제할 수 없습니다. 사용 여부를 변경해주세요.");
        String key = asset.getObjectKey();
        repository.delete(asset);
        repository.flush();
        if (key != null) TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cleanup(key);
            }
        });
    }

    public byte[] image(String section, UUID id) {
        String key = get(section, id).getObjectKey();
        if (key == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return storage.read(key);
    }

    private void cleanup(String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException exception) {
            log.warn("월드 에셋 파일 정리가 필요합니다. objectKey={}", key);
        }
    }
}

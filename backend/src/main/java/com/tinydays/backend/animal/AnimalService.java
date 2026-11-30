package com.tinydays.backend.animal;

import com.tinydays.backend.storage.*;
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
        this.animals = animals; this.assets = assets; this.storage = storage; this.validator = validator;
        this.animationJson=animationJson;
        this.ownedAnimals=ownedAnimals;
    }
    public Animal get(UUID id) { return animals.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)); }
    public AnimalAsset getAsset(UUID id) { return assets.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)); }
    public List<AnimalAsset> listAssets(UUID id) { get(id); return assets.findByAnimalIdOrderByGrowthStageAscActionAsc(id); }

    @Transactional
    public UUID create(Map<String, String> form) {
        String code = FormValues.text(form, "code", "동물 코드", 2, 50).toLowerCase(Locale.ROOT);
        if (!code.matches("[a-z][a-z0-9_-]{1,49}")) throw new IllegalArgumentException("동물 코드는 영문 소문자로 시작하고 영문·숫자·밑줄·하이픈만 사용할 수 있습니다.");
        if (animals.existsByCode(code)) throw new IllegalArgumentException("이미 사용 중인 동물 코드입니다.");
        return animals.saveAndFlush(new Animal(code, FormValues.text(form, "name", "이름", 1, 80),
            FormValues.text(form, "description", "설명", 0, 1000), "true".equals(form.get("active")))).getId();
    }

    @Transactional
    public void update(UUID id, Map<String, String> form) {
        var animal = get(id);
        long version;
        try { version = Long.parseLong(form.getOrDefault("version", "")); }
        catch (NumberFormatException exception) { throw new IllegalArgumentException("화면을 새로고침한 뒤 다시 저장해주세요."); }
        if (animal.getVersion() != version) throw new IllegalArgumentException("다른 창에서 변경된 동물입니다. 새로고침한 뒤 다시 저장해주세요.");
        animal.update(FormValues.text(form, "name", "이름", 1, 80), FormValues.text(form, "description", "설명", 0, 1000), "true".equals(form.get("active")));
        animals.flush();
    }

    @Transactional
    public void upload(UUID animalId, Map<String, String> form, MultipartFile file) {
        get(animalId);
        int stage = FormValues.number(form, "stage", "성장 단계", 1, 3);
        AnimalAction action;
        try { action = AnimalAction.valueOf(form.getOrDefault("action", "")); }
        catch (IllegalArgumentException exception) { throw new IllegalArgumentException("올바른 행동을 선택해주세요."); }
        if(action==AnimalAction.SHEET) throw new IllegalArgumentException("통합 시트는 PNG + JSON 업로드를 사용해주세요.");
        int fw = FormValues.number(form, "frameWidth", "프레임 너비", 1, 2048);
        int fh = FormValues.number(form, "frameHeight", "프레임 높이", 1, 2048);
        int count = FormValues.number(form, "frameCount", "프레임 수", 1, 256);
        int fps = FormValues.number(form, "fps", "FPS", 1, 30);
        var image = validator.validate(file, fw, fh, count);
        storeAsset(animalId,stage,action,image,fw,fh,count,fps,null);
    }

    @Transactional
    public void uploadSheet(UUID animalId, Map<String,String> form, MultipartFile file, MultipartFile json) {
        get(animalId);
        int stage=FormValues.number(form,"stage","성장 단계",1,3);
        var layout=animationJson.parse(json,file);
        var image=validator.validate(file,layout.width(),layout.height(),1);
        layout.validateImage((int)image.get("width"),(int)image.get("height"));
        storeAsset(animalId,stage,AnimalAction.SHEET,image,layout.width(),layout.height(),1,1,layout.json());
    }

    private void storeAsset(UUID animalId, int stage, AnimalAction action, Map<String,Object> image,
                            int fw, int fh, int count, int fps, String json) {
        var asset = assets.findByAnimalIdAndGrowthStageAndAction(animalId, stage, action)
            .orElseGet(() -> new AnimalAsset(animalId, stage, action));
        String oldKey = asset.getObjectKey();
        String key = "animals/" + animalId + "/" + UUID.randomUUID() + ".png";
        byte[] bytes = (byte[]) image.get("bytes");
        // Register cleanup before uploading: a failed upload can still have stored an object.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) cleanup(key);
            }
            @Override public void afterCommit() { if (oldKey != null) cleanup(oldKey); }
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
        assets.delete(asset); assets.flush(); deleteAfterCommit(List.of(asset.getObjectKey()));
    }

    @Transactional
    public void deleteAnimal(UUID id) {
        var animal = get(id);
        if(ownedAnimals.existsByAnimalId(id)) throw new IllegalArgumentException("사용자가 보유한 동물은 삭제할 수 없습니다. 사용 설정을 해제해주세요.");
        var files = assets.findByAnimalIdOrderByGrowthStageAscActionAsc(id);
        assets.deleteAll(files); assets.flush(); animals.delete(animal); animals.flush();
        deleteAfterCommit(files.stream().map(AnimalAsset::getObjectKey).toList());
    }
    private void deleteAfterCommit(List<String> keys) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { keys.forEach(AnimalService.this::cleanup); }
        });
    }
    private void cleanup(String key) {
        try { storage.delete(key); }
        catch (RuntimeException exception) { log.warn("동물 에셋 파일 정리가 필요합니다. objectKey={}", key); }
    }
}

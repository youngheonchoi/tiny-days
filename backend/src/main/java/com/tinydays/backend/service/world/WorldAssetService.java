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
        String code;
        do { code = type.toLowerCase(Locale.ROOT) + "_" + UUID.randomUUID().toString().replace("-", ""); }
        while (repository.existsByTypeAndCode(type, code));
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
        var copy = formWithToyDefaults(form);
        String grade = FormValues.text(copy, "grade", "등급", 1, 30);
        if (!List.of("일반", "특별", "희귀", "명품").contains(grade))
            throw new IllegalArgumentException("등급은 일반, 특별, 희귀, 명품 중 선택해주세요.");
        int gain = FormValues.number(copy, "intimacyGain", "친밀도 증가량", 1, 100);
        mapper.updateToy(grade, gain, asset.getId());
    }

    private Map<String,String> formWithToyDefaults(Map<String,String> form) {
        var copy=new HashMap<>(form);
        copy.putIfAbsent("grade","일반"); copy.putIfAbsent("intimacyGain","1");
        return copy;
    }

    public Map<String, String> toyDefinition(WorldAsset asset) {
        if (!asset.getType().equals("TOY")) return Map.of("grade", "일반", "intimacyGain", "1");
        var row = mapper.toyDefinition(asset.getId());
        return Map.of("grade", row.get("grade").toString(), "intimacyGain", row.get("intimacy_gain").toString());
    }

    private record BulkUpload(String name, Map<String,Object> image) {}

    @Transactional
    public int createBulk(String section, Map<String,String> form, List<MultipartFile> files) {
        typeFor(section);
        String label=switch(section) { case "maps" -> "타일"; case "structures" -> "구조물"; default -> "장난감"; };
        if (files == null || files.isEmpty() || files.size() > 50)
            throw new IllegalArgumentException("PNG 파일을 1~50개 선택해주세요.");
        if (files.stream().mapToLong(MultipartFile::getSize).sum() > PngSpriteValidator.MAX_BYTES)
            throw new IllegalArgumentException("선택한 파일의 전체 용량은 8MB 이하여야 합니다.");
        int price=section.equals("toys") ? 0 : FormValues.number(form,"price","가격",0,1000000);
        String grade="일반"; int intimacyGain=1;
        if (section.equals("toys")) {
            grade=FormValues.text(formWithToyDefaults(form),"grade","등급",1,30);
            if (!List.of("일반","특별","희귀","명품").contains(grade))
                throw new IllegalArgumentException("등급은 일반, 특별, 희귀, 명품 중 선택해주세요.");
            intimacyGain=FormValues.number(formWithToyDefaults(form),"intimacyGain","친밀도 증가량",1,100);
        }
        var uploads=new ArrayList<BulkUpload>();
        long totalBytes=0;
        // Validate the entire selection before writing rows or uploading objects.
        for (var file:files) {
            String filename=Optional.ofNullable(file.getOriginalFilename()).orElse("").replace('\\','/');
            filename=filename.substring(filename.lastIndexOf('/')+1);
            if (!filename.toLowerCase(Locale.ROOT).endsWith(".png"))
                throw new IllegalArgumentException("PNG 파일만 선택해주세요.");
            String name=filename.substring(0,filename.length()-4).strip();
            FormValues.text(Map.of("name",name),"name","파일명",1,80);
            Map<String,Object> image;
            try { image=validator.validate(file,1,1,1); }
            catch (IllegalArgumentException e) { throw new IllegalArgumentException(filename+": "+e.getMessage()); }
            if ((int)image.get("width")>2048 || (int)image.get("height")>2048)
                throw new IllegalArgumentException(filename+": "+label+" 가로·세로는 최대 2048px입니다.");
            totalBytes+=((byte[])image.get("bytes")).length;
            if (totalBytes>PngSpriteValidator.MAX_BYTES)
                throw new IllegalArgumentException("변환된 PNG의 전체 용량은 8MB 이하여야 합니다.");
            uploads.add(new BulkUpload(name,image));
        }
        for (var tile:uploads) {
            var id=create(section,Map.of("name",tile.name(),"price",Integer.toString(price),"active",Boolean.toString("true".equals(form.get("active"))),"grade",grade,"intimacyGain",Integer.toString(intimacyGain)));
            storeImage(get(section,id),tile.image(),(int)tile.image().get("width"),(int)tile.image().get("height"),1,1);
        }
        return uploads.size();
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
        storeImage(asset,image,fw,fh,count,fps);
    }

    private void storeImage(WorldAsset asset, Map<String,Object> image, int fw, int fh, int count, int fps) {
        String oldKey = asset.getObjectKey();
        String key = "world/" + asset.getType().toLowerCase(Locale.ROOT) + "/" + asset.getId() + "/" + UUID.randomUUID() + ".png";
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

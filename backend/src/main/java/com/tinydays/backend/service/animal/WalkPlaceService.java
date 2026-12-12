package com.tinydays.backend.service.animal;

import com.tinydays.backend.storage.AnimalAssetStorage;
import com.tinydays.backend.storage.PngSpriteValidator;
import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronization;

import com.tinydays.backend.mapper.animal.AnimalWalkMapper;
import com.tinydays.backend.mapper.world.WorldAssetRepository;
import com.tinydays.backend.util.animal.FormValues;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class WalkPlaceService {
    private final AnimalWalkMapper mapper;
    private final WorldAssetRepository items;
    private final AnimalAssetStorage storage;
    private final PngSpriteValidator validator;
    private static final Logger log=LoggerFactory.getLogger(WalkPlaceService.class);
    public WalkPlaceService(AnimalWalkMapper mapper, WorldAssetRepository items,
            AnimalAssetStorage storage, PngSpriteValidator validator) {
        this.mapper=mapper; this.items=items; this.storage=storage; this.validator=validator;
    }

    public void thumbnail(UUID id, long version, MultipartFile file) {
        mapper.place(id);
        var image=validator.validate(file,1,1,1);
        if ((int)image.get("width")!=640 || (int)image.get("height")!=360)
            throw new IllegalArgumentException("썸네일은 640 × 360px PNG로 등록해주세요.");
        String oldKey=mapper.thumbnailKey(id);
        String key="walks/"+id+"/"+UUID.randomUUID()+".png";
        // Files follow the database commit: keep the original on rollback.
        cleanupAfterTransaction(key,oldKey);
        if (!mapper.thumbnail(id,version,key)) throw new IllegalArgumentException("다른 창에서 변경되었어요. 새로고침 후 다시 등록해주세요.");
        storage.upload(key,(byte[])image.get("bytes"));
    }

    public void removeThumbnail(UUID id, long version) {
        mapper.place(id);
        String oldKey=mapper.thumbnailKey(id);
        if (!mapper.thumbnail(id,version,null)) throw new IllegalArgumentException("다른 창에서 변경되었어요. 새로고침 후 다시 확인해주세요.");
        cleanupAfterTransaction(null,oldKey);
    }

    public byte[] thumbnail(UUID id, boolean activeOnly) {
        var place=mapper.place(id);
        if (activeOnly && !place.active()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String key=mapper.thumbnailKey(id);
        if (key==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return storage.read(key);
    }

    private void cleanupAfterTransaction(String newKey, String oldKey) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status!=STATUS_COMMITTED && newKey!=null) cleanup(newKey);
            }
            @Override public void afterCommit() {
                if (oldKey!=null) cleanup(oldKey);
            }
        });
    }
    private void cleanup(String key) {
        try { storage.delete(key); }
        catch (RuntimeException exception) { log.warn("산책 썸네일 파일 정리가 필요합니다. objectKey={}",key); }
    }

    public UUID save(UUID id, Map<String,String> form) {
        String name=FormValues.text(form,"name","이름",1,80);
        String description=FormValues.text(form,"description","설명",0,1000);
        int chance=FormValues.number(form,"dropChance","발견 확률",0,100);
        var previous=id==null ? null : mapper.place(id);
        int fullnessCost=FormValues.number(Map.of("fullnessCost",form.getOrDefault("fullnessCost",previous==null ? "30" : Integer.toString(previous.fullnessCost()))),"fullnessCost","포만감 감소량",0,100);
        int intimacyGain=FormValues.number(Map.of("intimacyGain",form.getOrDefault("intimacyGain",previous==null ? "5" : Integer.toString(previous.intimacyGain()))),"intimacyGain","친밀도 증가량",0,100);
        int durationMinutes=FormValues.number(Map.of("durationMinutes",form.getOrDefault("durationMinutes",previous==null ? "60" : Integer.toString(previous.durationMinutes()))),"durationMinutes","산책 소요 시간",1,1440);
        int experienceReward=FormValues.number(Map.of("experienceReward",form.getOrDefault("experienceReward",previous==null ? "100" : Integer.toString(previous.experienceReward()))),"experienceReward","완료 경험치",0,1000000);
        boolean active="true".equals(form.get("active"));
        var weights=new HashMap<UUID,Integer>();
        for (var item:items.findAll()) if (item.getType().equals("TOY")) {
            String key="weight_"+item.getId();
            int weight=FormValues.number(Map.of(key,form.getOrDefault(key,"0")),key,"장난감 가중치",0,10000);
            if (weight>0) weights.put(item.getId(),weight);
        }
        if (active && chance>0 && weights.isEmpty()) throw new IllegalArgumentException("발견할 장난감을 하나 이상 지정해주세요. 장난감을 지급하지 않으려면 발견 확률을 0으로 설정해주세요.");
        if (id==null) { id=UUID.randomUUID(); mapper.create(id,name,description,active,chance,fullnessCost,intimacyGain,durationMinutes,experienceReward); }
        else {
            long version;
            try { version=Long.parseLong(form.getOrDefault("version","")); }
            catch (NumberFormatException e) { throw new IllegalArgumentException("새로고침 후 다시 저장해주세요."); }
            if (!mapper.update(id,version,name,description,active,chance,fullnessCost,intimacyGain,durationMinutes,experienceReward)) throw new IllegalArgumentException("다른 창에서 변경되었어요. 새로고침 후 다시 저장해주세요.");
        }
        mapper.replaceRewards(id,weights);
        return id;
    }
}

package com.tinydays.backend.service.animal;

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
    public WalkPlaceService(AnimalWalkMapper mapper, WorldAssetRepository items) { this.mapper=mapper; this.items=items; }

    public UUID save(UUID id, Map<String,String> form) {
        String name=FormValues.text(form,"name","이름",1,80);
        String description=FormValues.text(form,"description","설명",0,1000);
        int chance=FormValues.number(form,"dropChance","발견 확률",0,100);
        var previous=id==null ? null : mapper.place(id);
        int fullnessCost=FormValues.number(Map.of("fullnessCost",form.getOrDefault("fullnessCost",previous==null ? "30" : Integer.toString(previous.fullnessCost()))),"fullnessCost","포만감 감소량",0,100);
        int intimacyGain=FormValues.number(Map.of("intimacyGain",form.getOrDefault("intimacyGain",previous==null ? "5" : Integer.toString(previous.intimacyGain()))),"intimacyGain","친밀도 증가량",0,100);
        int durationMinutes=FormValues.number(Map.of("durationMinutes",form.getOrDefault("durationMinutes",previous==null ? "60" : Integer.toString(previous.durationMinutes()))),"durationMinutes","산책 소요 시간",1,1440);
        boolean active="true".equals(form.get("active"));
        var weights=new HashMap<UUID,Integer>();
        for (var item:items.findAll()) if (item.getType().equals("TOY")) {
            String key="weight_"+item.getId();
            int weight=FormValues.number(Map.of(key,form.getOrDefault(key,"0")),key,"장난감 가중치",0,10000);
            if (weight>0) weights.put(item.getId(),weight);
        }
        if (active && chance>0 && weights.isEmpty()) throw new IllegalArgumentException("발견할 장난감을 하나 이상 지정해주세요. 장난감을 지급하지 않으려면 발견 확률을 0으로 설정해주세요.");
        if (id==null) { id=UUID.randomUUID(); mapper.create(id,name,description,active,chance,fullnessCost,intimacyGain,durationMinutes); }
        else {
            long version;
            try { version=Long.parseLong(form.getOrDefault("version","")); }
            catch (NumberFormatException e) { throw new IllegalArgumentException("새로고침 후 다시 저장해주세요."); }
            if (!mapper.update(id,version,name,description,active,chance,fullnessCost,intimacyGain,durationMinutes)) throw new IllegalArgumentException("다른 창에서 변경되었어요. 새로고침 후 다시 저장해주세요.");
        }
        mapper.replaceRewards(id,weights);
        return id;
    }
}

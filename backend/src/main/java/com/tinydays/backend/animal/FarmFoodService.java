package com.tinydays.backend.animal;

import com.tinydays.backend.farm.*;
import com.tinydays.backend.member.MemberRepository;
import com.tinydays.backend.world.WorldAssetRepository;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class FarmFoodService {
    private final MemberRepository members;
    private final FarmRepository farms;
    private final FarmFoodDropRepository drops;
    private final FarmInventoryRepository inventory;
    private final WorldAssetRepository items;
    private final AnimalCareService care;
    public FarmFoodService(MemberRepository members,FarmRepository farms,FarmFoodDropRepository drops,
            FarmInventoryRepository inventory,WorldAssetRepository items,AnimalCareService care) {
        this.members=members; this.farms=farms; this.drops=drops; this.inventory=inventory; this.items=items; this.care=care;
    }
    public record Drop(UUID id,UUID itemId,double position,double startY,Instant createdAt,Instant landedAt,Instant expiresAt) {}
    public record State(List<Drop> drops,int returned,AnimalCareService.Result care) {}
    private ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT,message); }
    private Farm lock(UUID member,boolean active) {
        members.lockById(member).filter(m->!active||m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return farms.findByMemberId(member).orElseThrow(()->conflict("농장을 먼저 만들어주세요."));
    }
    public State list(UUID member) {
        var farm=lock(member,true); int returned=reclaim(farm,Instant.now());
        return state(farm,returned,null);
    }
    public void reclaim(UUID member) { reclaim(lock(member,false),Instant.now()); }
    private int reclaim(Farm farm,Instant now) {
        var expired=drops.findByFarmIdAndStatusAndExpiresAtLessThanEqual(farm.getId(),"ACTIVE",now);
        for(var drop:expired) {
            var stock=inventory.findByFarmIdAndWorldAssetId(farm.getId(),drop.getItemId());
            if(stock.isPresent()) stock.get().addOne();
            else inventory.saveAndFlush(new FarmInventoryItem(farm.getId(),drop.getItemId(),"FOOD",1));
            drop.reclaim();
        }
        drops.flush(); inventory.flush(); return expired.size();
    }
    private State state(Farm farm,int returned,AnimalCareService.Result result) {
        var active=drops.findByFarmIdAndStatusOrderByCreatedAtAsc(farm.getId(),"ACTIVE").stream().map(d->new Drop(d.getId(),d.getItemId(),d.getPosition(),d.getStartY(),d.getCreatedAt(),d.getCreatedAt().plusMillis(600),d.getExpiresAt())).toList();
        return new State(active,returned,result);
    }
    public State drop(UUID member,UUID id,UUID itemId,double position,double startY) {
        if(id==null||itemId==null||!Double.isFinite(position)||position<0||position>1||!Double.isFinite(startY)||startY<0||startY>1)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"먹이와 놓을 위치를 확인해주세요.");
        var farm=lock(member,true); var now=Instant.now(); int returned=reclaim(farm,now);
        var previous=drops.findById(id);
        if(previous.isPresent()) {
            var d=previous.get();
            if(!d.getFarmId().equals(farm.getId())||!d.getItemId().equals(itemId)||d.getPosition()!=position||d.getStartY()!=startY) throw conflict("이미 사용된 먹이 요청이에요.");
            return state(farm,returned,null);
        }
        if(drops.findByFarmIdAndStatusOrderByCreatedAtAsc(farm.getId(),"ACTIVE").size()>=8) throw conflict("바닥에는 먹이를 8개까지 놓을 수 있어요.");
        items.findById(itemId).filter(i->i.isActive()&&i.getType().equals("FOOD")).orElseThrow(()->conflict("사용 가능한 먹이를 선택해주세요."));
        var stock=inventory.findByFarmIdAndWorldAssetId(farm.getId(),itemId).orElseThrow(()->conflict("먹이가 부족해요. 상점에서 구입해주세요."));
        if(stock.getQuantity()==1) inventory.delete(stock); else stock.consumeOne();
        drops.saveAndFlush(new FarmFoodDrop(id,farm.getId(),itemId,position,startY,now)); inventory.flush();
        return state(farm,returned,null);
    }
    public State eat(UUID member,UUID dropId,UUID animalId) {
        var farm=lock(member,true); var now=Instant.now();
        var drop=drops.findById(dropId).filter(d->d.getFarmId().equals(farm.getId())).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"먹이를 찾을 수 없어요."));
        int returned=reclaim(farm,now);
        if(drop.getStatus().equals("EATEN")&&Objects.equals(drop.getConsumedBy(),animalId))
            return state(farm,returned,new AnimalCareService.Result(care.list(member),Long.toString(farm.getPoints()),"이미 먹은 먹이예요."));
        if(!drop.getStatus().equals("ACTIVE")) return state(farm,returned,null);
        if(now.isBefore(drop.getCreatedAt().plusMillis(600))) throw conflict("먹이가 바닥에 닿으면 먹을 수 있어요.");
        items.findById(drop.getItemId()).filter(i->i.isActive()).orElseThrow(()->conflict("현재 사용할 수 없는 먹이예요. 남은 먹이는 자동 회수됩니다."));
        var result=care.feedReserved(member,animalId);
        drop.eat(animalId); drops.flush();
        return state(farm,returned,result);
    }
}

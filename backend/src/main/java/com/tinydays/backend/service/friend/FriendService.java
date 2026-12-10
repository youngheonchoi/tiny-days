package com.tinydays.backend.service.friend;

import com.tinydays.backend.mapper.friend.FriendMapper;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.mapper.farm.*;
import com.tinydays.backend.mapper.animal.FarmAnimalRepository;
import com.tinydays.backend.mapper.world.WorldAssetRepository;
import com.tinydays.backend.entity.farm.*;
import com.tinydays.backend.entity.world.WorldAsset;
import com.tinydays.backend.service.animal.*;
import com.tinydays.backend.service.farm.*;
import com.tinydays.backend.storage.AnimalAssetStorage;
import com.tinydays.backend.controller.world.ClientWorldController.FloorTile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.*;
import java.util.*;

@Service
@Transactional
public class FriendService {
    private final FriendMapper mapper;
    private final MemberRepository members;
    private final FarmRepository farms;
    private final FarmInventoryRepository inventory;
    private final FarmAnimalRepository animals;
    private final WorldAssetRepository items;
    private final DecorationPlacementRepository placements;
    private final AnimalCareService care;
    private final AnimalShelterService shelter;
    private final FarmTileService tiles;
    private final DecorationService decorations;
    private final AnimalAssetStorage storage;
    public FriendService(FriendMapper mapper, MemberRepository members, FarmRepository farms, FarmInventoryRepository inventory,
            FarmAnimalRepository animals, WorldAssetRepository items, DecorationPlacementRepository placements,
            AnimalCareService care, AnimalShelterService shelter, FarmTileService tiles, DecorationService decorations, AnimalAssetStorage storage) {
        this.mapper=mapper; this.members=members; this.farms=farms; this.inventory=inventory; this.animals=animals;
        this.items=items; this.placements=placements; this.care=care; this.shelter=shelter; this.tiles=tiles; this.decorations=decorations; this.storage=storage;
    }
    public record Friend(UUID id, String nickname, String farmName, String grade, boolean greeted, boolean gifted, boolean petted, boolean giftFull, boolean available) {}
    public record Request(UUID id, String nickname, String farmName, String grade, boolean incoming, boolean available) {}
    public record State(String code, List<Friend> friends, List<Request> requests, boolean unread, Instant serverTime, Instant nextResetAt) {}
    public record NewsState(List<FriendMapper.News> news, Instant serverTime) {}
    public record Box(UUID id, String sender, String toyName, double position) {}
    public record Status(boolean unread, List<Box> gifts, Instant serverTime, Instant nextResetAt) {}
    public record VisitorAnimal(AnimalCareService.State state, AnimalShelterService.Preview sprite) {}
    public record VisitorDecoration(UUID id, double position, FloorTile sprite) {}
    public record Visit(UUID memberId, String nickname, String farmName, String grade, FloorTile floor,
                        List<VisitorDecoration> decorations, List<VisitorAnimal> animals, boolean petted, Instant serverTime) {}
    private ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT,message); }
    private void lock(UUID id) {
        if(id==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"친구를 선택해주세요.");
        members.lockById(id).filter(m->m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED,"사용할 수 없는 계정이에요."));
    }
    private void lockOther(UUID id, boolean requireActive) {
        // An unavailable friend must never invalidate the authenticated visitor's session.
        members.lockById(id).filter(m->!requireActive || m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"친구 계정을 찾을 수 없어요."));
    }
    private void pair(UUID a, UUID b) {
        pair(a,b,true);
    }
    private void pair(UUID a, UUID b, boolean requireOtherActive) {
        if(b==null || a.equals(b)) throw conflict("다른 친구를 선택해주세요.");
        if(a.toString().compareTo(b.toString())<0) { lock(a); lockOther(b,requireOtherActive); } else { lockOther(b,requireOtherActive); lock(a); }
    }
    private Farm farm(UUID member) { return farms.findByMemberId(member).orElseThrow(()->conflict("농장을 먼저 만들어주세요.")); }
    private void friends(UUID a, UUID b) {
        if(mapper.relation(a,b).filter(FriendMapper.Relation::accepted).isEmpty()) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"친구 관계를 다시 확인해주세요.");
    }
    private LocalDate day(Instant now) { return LocalDate.ofInstant(now,ZoneOffset.UTC); }
    private Instant next(Instant now) { return now.truncatedTo(java.time.temporal.ChronoUnit.DAYS).plusSeconds(86400); }
    public State state(UUID member) {
        lock(member); farm(member);
        var now=Instant.now(); var day=day(now);
        var list=new ArrayList<Friend>(); var requests=new ArrayList<Request>();
        for(var r:mapper.relations(member)) {
            var other=members.findById(r.otherId()); var f=farms.findByMemberId(r.otherId());
            if(other.isEmpty()) continue;
            boolean available=other.get().isActive() && f.isPresent();
            if(r.accepted()) list.add(new Friend(r.otherId(),other.get().getNickname(),f.map(Farm::getName).orElse("농장 없음"),f.map(v->v.getGrade().name()).orElse("SEED"),
                mapper.done(member,r.otherId(),day,"GREET"),mapper.done(member,r.otherId(),day,"GIFT"),mapper.done(member,r.otherId(),day,"PET"),mapper.giftLoad(r.otherId(),now)>=5,available));
            else requests.add(new Request(r.otherId(),other.get().getNickname(),f.map(Farm::getName).orElse("농장 없음"),
                f.map(v->v.getGrade().name()).orElse("SEED"),!r.requesterId().equals(member),available));
        }
        list.sort(Comparator.comparing(Friend::nickname).thenComparing(Friend::id));
        requests.sort(Comparator.comparing(Request::nickname));
        return new State(mapper.code(member),list,requests,mapper.unread(member,now),now,next(now));
    }
    public void request(UUID member, String code) {
        if(code==null || !code.strip().matches("[A-Za-z0-9]{16}")) throw conflict("친구 코드를 확인해주세요.");
        var target=mapper.byCode(code.strip().toUpperCase(Locale.ROOT)).orElseThrow(()->conflict("친구 코드를 찾을 수 없어요."));
        pair(member,target); farm(member); farm(target);
        if(mapper.relation(member,target).isPresent()) throw conflict("이미 친구이거나 요청이 진행 중이에요.");
        if(mapper.count(member)>=30 || mapper.count(target)>=30) throw conflict("친구는 최대 30명까지 맺을 수 있어요.");
        if(mapper.relations(member).size()>=100 || mapper.relations(target).size()>=100) throw conflict("대기 중인 요청을 먼저 정리해주세요.");
        mapper.request(member,target);
    }
    public void respond(UUID member, UUID other, boolean accept) {
        pair(member,other,accept); farm(member); if(accept) farm(other);
        var r=mapper.relation(member,other).orElseThrow(()->conflict("요청이 이미 처리되었어요."));
        if(r.accepted() || r.requesterId().equals(member)) throw conflict("받은 요청을 선택해주세요.");
        if(!accept) { mapper.remove(member,other); return; }
        if(mapper.count(member)>=30 || mapper.count(other)>=30) throw conflict("친구는 최대 30명까지 맺을 수 있어요.");
        mapper.accept(member,other);
    }
    public void remove(UUID member, UUID other) { pair(member,other,false); mapper.remove(member,other); }
    public void greet(UUID member, UUID other) {
        pair(member,other); friends(member,other);
        var mine=farm(member); var theirs=farm(other); var now=Instant.now();
        if(mapper.done(member,other,day(now),"GREET")) return;
        mapper.record(member,other,day(now),"GREET"); mine.earnPoints(10); theirs.earnPoints(10); farms.flush();
        mapper.news(other,member,"GREET",null,10,null,now);
    }
    public List<FarmTileService.Tile> toys(UUID member) {
        lock(member); farm(member);
        return tiles.list(member).stream().filter(t->t.category()==InventoryCategory.TOY && t.active() && Long.parseLong(t.available())>0).toList();
    }
    public void send(UUID member, UUID other, UUID item, UUID request) {
        if(item==null || request==null) throw conflict("보낼 장난감을 선택해주세요.");
        pair(member,other); friends(member,other); var mine=farm(member); farm(other);
        var previous=mapper.gift(request);
        if(previous.isPresent()) {
            var g=previous.get();
            if(!member.equals(g.senderId()) || !other.equals(g.recipientId()) || !item.equals(g.itemId())) throw conflict("이미 사용된 선물 요청이에요.");
            return;
        }
        var now=Instant.now();
        if(mapper.done(member,other,day(now),"GIFT")) throw conflict("오늘 이 친구에게 선물을 보냈어요.");
        if(mapper.giftLoad(other,now)>=5) throw conflict("친구가 오늘 받을 수 있는 선물이 가득 찼어요.");
        items.findById(item).filter(i->i.isActive()&&i.getType().equals("TOY")).orElseThrow(()->conflict("선물할 수 없는 장난감이에요."));
        var stock=inventory.findByFarmIdAndWorldAssetId(mine.getId(),item).orElseThrow(()->conflict("가방에 없는 장난감이에요."));
        long used=animals.findByFarmId(mine.getId()).stream().filter(a->item.equals(a.getToyItemId())).count()+placements.countByFarmIdAndItemId(mine.getId(),item);
        if(stock.getQuantity()<=used) throw conflict("사용하지 않는 장난감만 선물할 수 있어요.");
        if(stock.getQuantity()==1) inventory.delete(stock); else stock.consumeOne();
        inventory.flush();
        // Pick a free one of five spaced positions. Persist it across reconnects.
        var occupied=mapper.gifts(other); double position=0.2;
        for(double p:new double[]{0.2,0.35,0.5,0.65,0.8}) {
            if(occupied.stream().noneMatch(g->Math.abs(g.position()-p)<0.01)) { position=p; break; }
        }
        mapper.send(request,member,other,item,position,now); mapper.record(member,other,day(now),"GIFT");
        mapper.news(other,member,"GIFT",null,0,request,now);
    }
    public Status status(UUID member) {
        lock(member); farm(member); var now=Instant.now();
        var boxes=mapper.gifts(member).stream().map(g->new Box(g.id(),g.senderId()==null?"탈퇴한 사용자":members.findById(g.senderId()).map(m->m.getNickname()).orElse("탈퇴한 사용자"),items.findById(g.itemId()).map(WorldAsset::getName).orElse("장난감"),g.position())).toList();
        return new Status(mapper.unread(member,now),boxes,now,next(now));
    }
    public void collect(UUID member, UUID id) {
        lock(member); var f=farm(member);
        var g=mapper.gift(id).filter(v->v.recipientId().equals(member)).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"선물을 찾을 수 없어요."));
        if(g.collectedAt()!=null) return;
        var stock=inventory.findByFarmIdAndWorldAssetId(f.getId(),g.itemId());
        if(stock.isPresent()) stock.get().addOne(); else inventory.save(new FarmInventoryItem(f.getId(),g.itemId(),"TOY",1));
        inventory.flush(); mapper.collect(id,Instant.now());
    }
    public NewsState news(UUID member) { lock(member); var now=Instant.now(); return new NewsState(mapper.news(member,now),now); }
    public void read(UUID member, Instant through) {
        lock(member); if(through==null) throw conflict("확인한 소식을 다시 불러와주세요."); mapper.read(member,through,Instant.now());
    }
    private FloorTile image(WorldAsset item) {
        if(item.getObjectKey()==null) return null;
        try { return new FloorTile(item.getName(),"data:image/png;base64,"+Base64.getEncoder().encodeToString(storage.read(item.getObjectKey())),item.getImageWidth(),item.getFrameWidth(),item.getFrameHeight(),item.getFrameCount(),item.getFps()); }
        catch(com.tinydays.backend.storage.StorageException e) { throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"농장 이미지를 불러오지 못했어요."); }
    }
    public Visit visit(UUID member, UUID other) {
        pair(member,other); friends(member,other); farm(member); var f=farm(other);
        var states=care.list(other);
        var creatures=states.stream().filter(a->a.walkEndsAt()==null).map(a->new VisitorAnimal(a,a.hasImage()?shelter.ownedPreview(other,a.ownedAnimalId()):null)).toList();
        var decor=decorations.state(other).placements().stream().map(p->new VisitorDecoration(p.id(),p.position(),image(decorations.image(other,p.itemId())))).toList();
        var floor=tiles.equipped(other).map(this::image).orElse(null); var now=Instant.now();
        return new Visit(other,members.findById(other).orElseThrow().getNickname(),f.getName(),f.getGrade().name(),floor,decor,creatures,mapper.done(member,other,day(now),"PET"),now);
    }
    public Visit pet(UUID member, UUID other, UUID animal) {
        pair(member,other); friends(member,other); var mine=farm(member); var f=farm(other); var now=Instant.now();
        if(mapper.done(member,other,day(now),"PET")) throw conflict("오늘 이 농장의 동물을 이미 쓰다듬었어요.");
        var state=care.list(other).stream().filter(a->a.ownedAnimalId().equals(animal)).findFirst().orElseThrow(()->conflict("동물을 다시 확인해주세요."));
        now=Instant.now();
        var e=animals.findById(animal).filter(a->f.getId().equals(a.getFarmId())&&!a.isSheltered()).orElseThrow(()->conflict("동물을 다시 확인해주세요."));
        if(!"PET".equals(state.bubble()) || e.isWalking(now)) throw conflict("하트 말풍선이 있는 동물만 쓰다듬을 수 있어요.");
        int gain=e.pet(now,1); mine.earnPoints(10); animals.flush(); farms.flush();
        mapper.record(member,other,day(now),"PET"); mapper.news(other,member,"PET",state.name(),gain,null,now);
        return visit(member,other);
    }
}

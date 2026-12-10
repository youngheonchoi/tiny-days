package com.tinydays.backend.service.coupon;

import com.tinydays.backend.mapper.coupon.CouponMapper;
import com.tinydays.backend.mapper.farm.*;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.mapper.world.WorldAssetRepository;
import com.tinydays.backend.entity.farm.FarmInventoryItem;
import com.tinydays.backend.util.animal.FormValues;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class CouponService {
    private final CouponMapper coupons;
    private final WorldAssetRepository items;
    private final MemberRepository members;
    private final FarmRepository farms;
    private final FarmInventoryRepository inventory;
    public CouponService(CouponMapper coupons, WorldAssetRepository items, MemberRepository members,
                         FarmRepository farms, FarmInventoryRepository inventory) {
        this.coupons=coupons; this.items=items; this.members=members; this.farms=farms; this.inventory=inventory;
    }
    public static String code(String value) {
        if (value==null || value.length()>80) throw new IllegalArgumentException("쿠폰번호는 영문·숫자·밑줄·하이픈 4~40자로 입력해주세요.");
        String code=value.strip().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9_-]{4,40}")) throw new IllegalArgumentException("쿠폰번호는 영문·숫자·밑줄·하이픈 4~40자로 입력해주세요.");
        return code;
    }
    private static Instant date(Map<String,String> form,String key) {
        String value=form.getOrDefault(key,"").strip();
        if (value.isEmpty()) return null;
        try { return LocalDateTime.parse(value).atZone(ZoneId.of("Asia/Seoul")).toInstant(); }
        catch (java.time.format.DateTimeParseException e) { throw new IllegalArgumentException("사용 기간을 확인해주세요."); }
    }
    @Transactional
    public UUID create(Map<String,String> form) {
        String code=code(form.get("code"));
        String name=FormValues.text(form,"name","쿠폰 이름",1,80);
        long points=FormValues.number(form,"points","포인트",0,1000000000);
        Instant start=date(form,"startsAt"),end=date(form,"expiresAt");
        if (start!=null && end!=null && !end.isAfter(start)) throw new IllegalArgumentException("종료 시각은 시작 시각보다 늦어야 합니다.");
        Long max=form.getOrDefault("maxUses","").isBlank()?null:(long)FormValues.number(form,"maxUses","전체 사용 한도",1,1000000000);
        var rewards=new LinkedHashMap<UUID,Long>();
        for (var entry:form.entrySet()) if (entry.getKey().startsWith("quantity_") && !entry.getValue().isBlank() && !entry.getValue().equals("0")) {
            UUID item;
            try { item=UUID.fromString(entry.getKey().substring(9)); }
            catch (IllegalArgumentException e) { throw new IllegalArgumentException("보상 아이템을 확인해주세요."); }
            rewards.put(item,(long)FormValues.number(form,entry.getKey(),"보상 수량",1,9999));
        }
        if (rewards.size()>100) throw new IllegalArgumentException("아이템 보상은 최대 100종까지 지정해주세요.");
        if (points==0 && rewards.isEmpty()) throw new IllegalArgumentException("포인트 또는 가방 아이템 보상을 하나 이상 지정해주세요.");
        var definitions=items.findAllById(rewards.keySet());
        if (definitions.size()!=rewards.size()) throw new IllegalArgumentException("등록된 아이템을 선택해주세요.");
        for (var item:definitions) {
            if (!Set.of("STRUCTURE","MAP_TILE","TOY").contains(item.getType()) || !item.isActive())
                throw new IllegalArgumentException("사용 중인 장식·바닥·장난감만 보상으로 지정할 수 있습니다.");
            if (item.getType().equals("MAP_TILE") && rewards.get(item.getId())!=1) throw new IllegalArgumentException("바닥 보상은 1개만 지정할 수 있습니다.");
        }
        if (coupons.existsCode(code)) throw new IllegalArgumentException("이미 발급한 쿠폰번호입니다. 다른 번호를 입력해주세요.");
        UUID id=UUID.randomUUID();
        try { coupons.create(id,code,name,points,start,end,max); }
        catch (DuplicateKeyException e) { throw new IllegalArgumentException("이미 발급한 쿠폰번호입니다. 다른 번호를 입력해주세요."); }
        definitions.forEach(item -> coupons.addReward(id,item.getId(),item.getType(),rewards.get(item.getId())));
        return id;
    }
    @Transactional
    public void setActive(UUID id, Map<String,String> form) {
        long version;
        try { version=Long.parseLong(form.getOrDefault("version","")); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("새로고침 후 다시 시도해주세요."); }
        String active=form.get("active");
        if (!"true".equals(active) && !"false".equals(active)) throw new IllegalArgumentException("쿠폰 상태를 확인해주세요.");
        if (!coupons.setActive(id,version,Boolean.parseBoolean(active))) throw new IllegalArgumentException("다른 창에서 변경되었어요. 새로고침 후 다시 시도해주세요.");
    }
    public record ItemReward(String name, String type, String quantity) {}
    public record Receipt(String code, String points, List<ItemReward> items) {}
    private static ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT,message); }
    @Transactional
    public Receipt redeem(UUID memberId, String value) {
        // Same first lock as all farm mutations and withdrawal. Coupon row serializes the global limit.
        members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        String code;
        try { code=code(value); } catch (IllegalArgumentException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,e.getMessage()); }
        var farm=farms.findByMemberId(memberId).orElseThrow(() -> conflict("농장을 만든 뒤 쿠폰을 사용해주세요."));
        var coupon=coupons.lockCode(code).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"쿠폰번호를 다시 확인해주세요."));
        if (coupons.redeemed(memberId,coupon.id())) throw conflict("이미 사용한 쿠폰이에요.");
        Instant now=Instant.now();
        if (!coupon.active()) throw conflict("사용이 중지된 쿠폰이에요.");
        if (coupon.startsAt()!=null && now.isBefore(coupon.startsAt())) throw conflict("아직 사용할 수 없는 쿠폰이에요. 사용 시작일을 확인해주세요.");
        if (coupon.expiresAt()!=null && !now.isBefore(coupon.expiresAt())) throw conflict("사용 기간이 지난 쿠폰이에요.");
        if (coupon.maxUses()!=null && coupon.usedCount()>=coupon.maxUses()) throw conflict("사용 한도가 모두 소진된 쿠폰이에요.");
        var rewards=coupons.rewards(coupon.id());
        if (coupon.points()==0 && rewards.isEmpty()) throw conflict("쿠폰 보상을 확인 중이에요. 문의해주세요.");
        try {
            for (var reward:rewards) {
                if (!reward.active()) throw conflict("쿠폰 보상을 확인 중이에요. 문의해주세요.");
                var stock=inventory.findByFarmIdAndWorldAssetId(farm.getId(),reward.itemId());
                if (stock.isPresent()) {
                    if (reward.type().equals("MAP_TILE")) throw conflict("이미 보유한 바닥이 포함되어 있어요. 쿠폰은 사용되지 않았습니다.");
                    stock.get().addQuantity(reward.quantity());
                } else inventory.save(new FarmInventoryItem(farm.getId(),reward.itemId(),reward.type(),reward.quantity()));
            }
            if (coupon.points()>0) farm.earnPoints(coupon.points());
            inventory.flush();
            farms.flush();
            coupons.redeem(memberId,coupon.id());
        } catch (ArithmeticException e) { throw conflict("보유 수량 또는 포인트 한도를 초과해 쿠폰을 사용하지 못했어요."); }
        return new Receipt(coupon.code(),Long.toString(coupon.points()),rewards.stream().map(r -> new ItemReward(r.name(),r.type(),Long.toString(r.quantity()))).toList());
    }
}

package com.tinydays.backend.controller.admin;

import com.tinydays.backend.mapper.coupon.CouponMapper;
import com.tinydays.backend.mapper.world.WorldAssetRepository;
import com.tinydays.backend.entity.world.WorldAsset;
import com.tinydays.backend.service.coupon.CouponService;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/coupons")
public class CouponAdminController {
    private final CouponMapper mapper;
    private final CouponService service;
    private final WorldAssetRepository items;
    public CouponAdminController(CouponMapper mapper,CouponService service,WorldAssetRepository items) { this.mapper=mapper; this.service=service; this.items=items; }
    @GetMapping String list(@RequestParam(defaultValue="0") int page,Model model) {
        page=Math.max(0,Math.min(page,1000000));
        model.addAttribute("coupons",mapper.list(page)); model.addAttribute("page",page); model.addAttribute("total",mapper.count());
        model.addAttribute("dates",this);
        return "admin/coupons/list";
    }
    @GetMapping("/new") String create(Model model) { model.addAttribute("form",Map.of("points","0")); return form(model); }
    private String form(Model model) {
        model.addAttribute("items",items.findAll().stream().filter(i -> i.isActive() && Set.of("STRUCTURE","MAP_TILE","TOY").contains(i.getType()))
                .sorted(Comparator.comparing(WorldAsset::getType).thenComparing(WorldAsset::getName)).toList());
        return "admin/coupons/new";
    }
    @PostMapping String create(@RequestParam Map<String,String> values,Model model,RedirectAttributes redirect) {
        try {
            UUID id=service.create(values); redirect.addFlashAttribute("message","쿠폰을 발급했습니다. 쿠폰번호를 게시판에 안내해주세요.");
            return "redirect:/admin/coupons/"+id;
        } catch (IllegalArgumentException e) { model.addAttribute("error",e.getMessage()); model.addAttribute("form",values); return form(model); }
    }
    @GetMapping("/{id}") String detail(@PathVariable UUID id,Model model) {
        model.addAttribute("coupon",mapper.get(id)); model.addAttribute("rewards",mapper.rewards(id));
        model.addAttribute("redemptions",mapper.recent(id)); model.addAttribute("dates",this);
        return "admin/coupons/detail";
    }
    @PostMapping("/{id}/status") String status(@PathVariable UUID id,@RequestParam Map<String,String> form,RedirectAttributes redirect) {
        try { service.setActive(id,form); redirect.addFlashAttribute("message","쿠폰 상태를 변경했습니다."); }
        catch (IllegalArgumentException e) { redirect.addFlashAttribute("error",e.getMessage()); }
        return "redirect:/admin/coupons/"+id;
    }
    public String format(Instant instant) { return instant==null?"—":DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.of("Asia/Seoul")).format(instant); }
    public String state(CouponMapper.Coupon coupon) {
        if (!coupon.active()) return "중지";
        Instant now=Instant.now();
        if (coupon.expiresAt()!=null && !now.isBefore(coupon.expiresAt())) return "만료";
        if (coupon.maxUses()!=null && coupon.usedCount()>=coupon.maxUses()) return "한도 소진";
        if (coupon.startsAt()!=null && now.isBefore(coupon.startsAt())) return "사용 예정";
        return "사용 가능";
    }
}

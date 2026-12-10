package com.tinydays.backend.controller.coupon;

import com.tinydays.backend.service.coupon.*;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/client/me/coupons")
public class ClientCouponController {
    private final CouponService coupons;
    private final CouponRateLimiter limiter;
    public ClientCouponController(CouponService coupons,CouponRateLimiter limiter) { this.coupons=coupons; this.limiter=limiter; }
    public record Redeem(String code) {}
    @PostMapping public CouponService.Receipt redeem(Authentication auth,@RequestBody Redeem form) {
        UUID member=(UUID)auth.getPrincipal();
        limiter.check(member);
        return coupons.redeem(member,form.code());
    }
}

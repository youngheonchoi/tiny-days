package com.tinydays.backend.service.coupon;

import java.time.Instant;
import java.util.*;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CouponRateLimiter {
    private record Window(Instant endsAt, int count) {}
    private final Map<UUID,Window> windows = new HashMap<>();
    public synchronized void check(UUID member) {
        Instant now=Instant.now();
        var window=windows.get(member);
        if (window==null || !now.isBefore(window.endsAt())) {
            if (windows.size()>=10000) purge();
            if (windows.size()>=10000 && window==null) throw limited();
            windows.put(member,new Window(now.plusSeconds(60),1));
        } else {
            if (window.count()>=10) throw limited();
            windows.put(member,new Window(window.endsAt(),window.count()+1));
        }
    }
    private static ResponseStatusException limited() {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"쿠폰 입력이 많아요. 1분 뒤 다시 시도해주세요.") {
            @Override public HttpHeaders getHeaders() {
                var headers=new HttpHeaders(); headers.set(HttpHeaders.RETRY_AFTER,"60"); return headers;
            }
        };
    }
    public synchronized void forget(UUID member) { windows.remove(member); }
    @Scheduled(fixedDelay=60000)
    public synchronized void purge() { Instant now=Instant.now(); windows.values().removeIf(w -> !now.isBefore(w.endsAt())); }
}

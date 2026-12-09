package com.tinydays.backend.service.auth;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.assertj.core.api.Assertions.*;

class LoginAttemptRateLimiterTests {
    private final AtomicLong millis = new AtomicLong(1_000_000);
    private final LoginAttemptRateLimiter limiter = new LoginAttemptRateLimiter(new Clock() {
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
        public Instant instant() { return Instant.ofEpochMilli(millis.get()); }
    });

    @Test void blocksEleventhRequestButAllowsOtherAddressesAndRecoversAtExpiry() {
        for (int i = 0; i < 10; i++) limiter.check("192.0.2.1");
        assertThatThrownBy(() -> limiter.check("192.0.2.1")).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode().value()).isEqualTo(429);
            assertThat(e.getHeaders().getFirst("Retry-After")).isEqualTo("60");
        });
        limiter.check("192.0.2.2");
        millis.addAndGet(59_001);
        assertThatThrownBy(() -> limiter.check("192.0.2.1")).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getHeaders().getFirst("Retry-After")).isEqualTo("1"));
        millis.addAndGet(999);
        limiter.check("192.0.2.1");
    }

    @Test void rollingWindowDoesNotResetAtClockMinuteBoundary() {
        for (int i = 0; i < 5; i++) limiter.check("192.0.2.1");
        millis.addAndGet(30_000);
        for (int i = 0; i < 5; i++) limiter.check("192.0.2.1");
        millis.addAndGet(30_000);
        for (int i = 0; i < 5; i++) limiter.check("192.0.2.1");
        assertThatThrownBy(() -> limiter.check("192.0.2.1")).isInstanceOf(ResponseStatusException.class);
    }

    @Test void concurrentRequestsCannotExceedLimit() throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(20)) {
            var tasks = new java.util.ArrayList<Future<Boolean>>();
            for (int i = 0; i < 20; i++) tasks.add(pool.submit(() -> {
                start.await();
                try { limiter.check("192.0.2.1"); return true; }
                catch (ResponseStatusException e) { return false; }
            }));
            start.countDown();
            int accepted = 0;
            for (var task : tasks) if (task.get(10, TimeUnit.SECONDS)) accepted++;
            assertThat(accepted).isEqualTo(10);
        }
    }

    @Test void addressStorageIsBoundedAndExpiredEntriesAreRemoved() {
        for (int i = 0; i < 10_000; i++) limiter.check("address-" + i);
        assertThatThrownBy(() -> limiter.check("new-address")).isInstanceOf(ResponseStatusException.class);
        // Existing addresses still have their own allowance when storage is full.
        limiter.check("address-0");
        millis.addAndGet(60_000);
        limiter.purge();
        limiter.check("new-address");
        limiter.check("address-0");
    }
}

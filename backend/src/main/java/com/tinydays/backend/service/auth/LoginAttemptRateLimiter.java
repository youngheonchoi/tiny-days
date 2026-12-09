package com.tinydays.backend.service.auth;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

@Service
public class LoginAttemptRateLimiter {
    private static final int LIMIT = 10;
    private static final long WINDOW_MILLIS = 60_000;
    private static final int MAX_ADDRESSES = 10_000;
    private final Map<String, ArrayDeque<Long>> requests = new HashMap<>();
    private final Clock clock;

    @Autowired
    public LoginAttemptRateLimiter() {
        this(Clock.systemUTC());
    }

    LoginAttemptRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized void check(String address) {
        long now = clock.millis();
        var recent = requests.get(address);
        if (recent == null) {
            if (requests.size() >= MAX_ADDRESSES) {
                purge();
                if (requests.size() >= MAX_ADDRESSES) throw limited(60);
            }
            recent = new ArrayDeque<>();
            requests.put(address, recent);
        }
        expire(recent, now);
        if (recent.size() >= LIMIT) {
            throw limited(Math.max(1, (recent.getFirst() + WINDOW_MILLIS - now + 999) / 1000));
        }
        recent.addLast(now);
    }

    @Scheduled(fixedDelay = 60_000)
    public synchronized void purge() {
        long now = clock.millis();
        requests.values().removeIf(recent -> {
            expire(recent, now);
            return recent.isEmpty();
        });
    }

    private static void expire(ArrayDeque<Long> recent, long now) {
        while (!recent.isEmpty() && recent.getFirst() <= now - WINDOW_MILLIS) recent.removeFirst();
    }

    private static ResponseStatusException limited(long seconds) {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "로그인 요청이 많아요. 잠시 후 다시 시도해주세요.") {
            @Override
            public HttpHeaders getHeaders() {
                var headers = new HttpHeaders();
                headers.set(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
                return headers;
            }
        };
    }
}

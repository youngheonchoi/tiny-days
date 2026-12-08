package com.tinydays.backend.service.auth;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.time.Instant;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

@Service
@org.springframework.scheduling.annotation.EnableScheduling
public class DesktopLoginService {
    // Short-lived browser handoffs only. Deploy behind a single instance/sticky routing.
    private final Map<UUID, Attempt> attempts = new HashMap<>();
    private final ClientAccountService accounts;
    private final LegalPolicyService policies;

    public DesktopLoginService(ClientAccountService accounts, LegalPolicyService policies) {
        this.accounts = accounts;
        this.policies = policies;
    }

    private static final class Attempt {
        final String challenge;
        final Instant expires = Instant.now().plusSeconds(300);
        UUID member;
        ClientAccountService.GoogleIdentity signup;
        String error;
        boolean started;

        Attempt(String challenge) {
            this.challenge = challenge;
        }
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60000)
    public synchronized void purge() {
        attempts.values().removeIf(a -> !a.expires.isAfter(Instant.now()));
    }

    public synchronized UUID create(String challenge) {
        purge();
        if (challenge == null || !challenge.matches("[a-f0-9]{64}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (attempts.size() >= 1000) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        UUID id = UUID.randomUUID();
        attempts.put(id, new Attempt(challenge));
        return id;
    }

    private Attempt get(UUID id) {
        purge();
        var a = attempts.get(id);
        if (a == null) throw new ResponseStatusException(HttpStatus.GONE, "로그인 시간이 만료되었습니다. 다시 시도해주세요.");
        return a;
    }

    public synchronized void begin(UUID id) {
        var a = get(id);
        if (a.started) throw new ResponseStatusException(HttpStatus.CONFLICT);
        a.started = true;
    }

    public synchronized void complete(UUID id, UUID member) {
        var a = get(id);
        if (!a.started) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        a.member = member;
    }

    public synchronized void fail(UUID id) {
        var a = attempts.get(id);
        if (a != null) a.error = "Google 로그인을 완료하지 못했어요. 다시 시도해주세요.";
    }

    public synchronized void completeGoogle(UUID id, org.springframework.security.oauth2.core.oidc.user.OidcUser user) {
        var a = get(id);
        if (!a.started || a.member != null || a.signup != null) throw new ResponseStatusException(HttpStatus.CONFLICT);
        var identity = accounts.verifiedIdentity(user);
        a.member = accounts.existingGoogleMember(identity);
        if (a.member == null) a.signup = identity;
    }

    private void verify(Attempt a, String verifier) {
        if (verifier == null || !verifier.matches("[A-Za-z0-9_-]{43}") || !MessageDigest.isEqual(a.challenge.getBytes(StandardCharsets.US_ASCII), ClientAccountService.hash(verifier).getBytes(StandardCharsets.US_ASCII)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    public synchronized Map<String, Object> register(UUID id, String verifier, String terms, String privacy, boolean accepted, boolean ageConfirmed) {
        var a = get(id);
        verify(a, verifier);
        if (a.error != null || a.signup == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "다시 로그인해주세요.");
        a.member = accounts.registerGoogle(a.signup, terms, privacy, accepted, ageConfirmed);
        a.signup = null;
        return exchange(id, verifier);
    }

    public synchronized void cancel(UUID id, String verifier) {
        var a = get(id);
        verify(a, verifier);
        attempts.remove(id);
    }

    public synchronized Map<String, Object> exchange(UUID id, String verifier) {
        var a = get(id);
        verify(a, verifier);
        if (a.error != null) {
            attempts.remove(id);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, a.error);
        }
        if (a.signup != null) return Map.of("pending", false, "signupRequired", true, "policies", policies.metadata());
        if (a.member == null) return Map.of("pending", true);
        String token = accounts.issueSession(a.member);
        attempts.remove(id);
        return Map.of("pending", false, "token", token);
    }
}

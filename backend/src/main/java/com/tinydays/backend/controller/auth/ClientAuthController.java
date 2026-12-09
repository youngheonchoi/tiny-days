package com.tinydays.backend.controller.auth;

import com.tinydays.backend.config.ClientSecurityConfig;
import com.tinydays.backend.service.auth.ClientAccountService;
import com.tinydays.backend.service.auth.DesktopLoginService;
import com.tinydays.backend.service.auth.LoginAttemptRateLimiter;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.*;

import java.util.*;

@RestController
public class ClientAuthController {
    private final com.tinydays.backend.service.auth.LegalPolicyService legalPolicies;
    private final DesktopLoginService login;
    private final ClientAccountService accounts;
    private final boolean enabled;
    private final LoginAttemptRateLimiter rateLimiter;

    public ClientAuthController(DesktopLoginService login, ClientAccountService accounts, @Value("${app.google.client-secret:}") String secret,
                                com.tinydays.backend.service.auth.LegalPolicyService legalPolicies, LoginAttemptRateLimiter rateLimiter) {
        this.login = login;
        this.accounts = accounts;
        this.legalPolicies = legalPolicies;
        this.rateLimiter = rateLimiter;
        enabled = !secret.isBlank();
    }

    @PostMapping("/api/client/login-attempts")
    Map<String, Object> start(@RequestBody Map<String, String> form, HttpServletRequest request) {
        // Use the container's address; never trust forwarding headers directly here.
        rateLimiter.check(request.getRemoteAddr());
        if (!enabled) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google 로그인 설정을 확인해주세요.");
        return Map.of("attemptId", login.create(form.get("challenge")).toString());
    }

    @GetMapping("/auth/desktop/start")
    void browser(@RequestParam UUID attempt, HttpServletRequest request, HttpServletResponse response) throws java.io.IOException {
        if (!enabled) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        login.begin(attempt);
        var previous = request.getSession(false);
        if (previous != null) previous.invalidate();
        request.getSession(true).setAttribute(ClientSecurityConfig.ATTEMPT, attempt);
        response.sendRedirect(request.getContextPath() + "/oauth2/authorization/google");
    }

    @PostMapping("/api/client/login-attempts/{id}/exchange")
    Map<String, Object> exchange(@PathVariable UUID id, @RequestBody Map<String, String> form) {
        return login.exchange(id, form.get("verifier"));
    }

    @GetMapping("/api/client/me")
    Map<String, Object> me(Authentication authentication) {
        return accounts.profile((UUID) authentication.getPrincipal());
    }

    public record SignupForm(String verifier, String termsVersion, String privacyVersion, boolean termsAccepted, boolean ageConfirmed) {}

    @PostMapping("/api/client/login-attempts/{id}/register")
    Map<String, Object> register(@PathVariable UUID id, @RequestBody SignupForm form) {
        return login.register(id, form.verifier(), form.termsVersion(), form.privacyVersion(), form.termsAccepted(), form.ageConfirmed());
    }

    @PostMapping("/api/client/login-attempts/{id}/cancel")
    ResponseEntity<Void> cancel(@PathVariable UUID id, @RequestBody Map<String, String> form) {
        login.cancel(id, form.get("verifier"));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/client/policies")
    Map<String, Object> policies() { return legalPolicies.metadata(); }

    @PostMapping("/api/client/farm")
    Map<String, Object> farm(Authentication authentication, @RequestBody Map<String, String> form) {
        return accounts.createFarm((UUID) authentication.getPrincipal(), form);
    }

    @PostMapping("/api/client/logout")
    ResponseEntity<Void> logout(@RequestHeader("Authorization") String header) {
        accounts.logout(header.substring(7));
        return ResponseEntity.noContent().build();
    }

    @GetMapping(value = "/auth/result", produces = MediaType.TEXT_HTML_VALUE)
    String result(@RequestParam(required = false) String success) {
        // Fixed HTML: OAuth codes, tokens and user data never enter the completion page.
        return "<!doctype html><html lang='ko'><meta charset='UTF-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>Tiny Days</title><body style='font-family:sans-serif;text-align:center;padding:20vh 24px;background:#f5f3eb;color:#34442e'><h1>Tiny Days</h1><p>" + (success != null ? "로그인이 완료되었어요. Tiny Days로 돌아가주세요." : "로그인을 완료하지 못했어요. Tiny Days에서 다시 시도해주세요.") + "</p></body></html>";
    }
}

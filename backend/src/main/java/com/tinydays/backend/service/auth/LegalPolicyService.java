package com.tinydays.backend.service.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@Service
public class LegalPolicyService {
    public static final String VERSION = "2026-12-08.1";
    private final boolean ready;
    private final Map<String, String> pages;
    @org.springframework.beans.factory.annotation.Autowired
    public LegalPolicyService(@Value("${app.legal.registration-enabled:false}") boolean enabled,
                              @Value("${app.legal.allow-draft-registration:false}") boolean allowDraft,
                              org.springframework.core.env.Environment environment) throws java.io.IOException {
        this(enabled, Map.of("privacy", read("privacy"), "terms", read("terms")),
                allowDraft && environment.matchesProfiles("local"));
    }
    public LegalPolicyService(boolean enabled) throws java.io.IOException {
        this(enabled, Map.of("privacy", read("privacy"), "terms", read("terms")));
    }
    LegalPolicyService(boolean enabled, Map<String, String> pages) {
        this(enabled, pages, false);
    }
    private LegalPolicyService(boolean enabled, Map<String, String> pages, boolean localDraft) {
        this.pages = Map.copyOf(pages);
        ready = enabled && (localDraft || pages.values().stream().noneMatch(p -> p.contains("[확정 필요") || p.contains("[공개 전 확정]")));
    }
    private static String read(String name) throws java.io.IOException {
        return new ClassPathResource("policies/" + name + ".html").getContentAsString(StandardCharsets.UTF_8);
    }
    public String content(String name) { return pages.get(name); }
    public Map<String, Object> metadata() {
        return Map.of("termsVersion", VERSION, "privacyVersion", VERSION, "registrationEnabled", ready);
    }
    public void validate(String terms, String privacy, boolean accepted, boolean ageConfirmed) {
        if (!ready) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "가입 안내를 준비하고 있어요. 잠시 후 다시 확인해주세요.");
        if (!VERSION.equals(terms) || !VERSION.equals(privacy))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "가입 안내가 변경되었어요. 다시 로그인해 확인해주세요.");
        if (!accepted || !ageConfirmed)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이용약관 동의와 만 14세 이상 확인이 필요해요.");
    }
}

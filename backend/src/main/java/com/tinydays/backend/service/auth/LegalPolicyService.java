package com.tinydays.backend.service.auth;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@Service
public class LegalPolicyService {
    public static final String VERSION = "2026-12-08.1";
    private final Map<String, String> pages;
    @org.springframework.beans.factory.annotation.Autowired
    public LegalPolicyService() throws java.io.IOException {
        this(Map.of("privacy", read("privacy"), "terms", read("terms")));
    }
    LegalPolicyService(Map<String, String> pages) {
        this.pages = Map.copyOf(pages);
    }
    private static String read(String name) throws java.io.IOException {
        return new ClassPathResource("policies/" + name + ".html").getContentAsString(StandardCharsets.UTF_8);
    }
    public String content(String name) { return pages.get(name); }
    public Map<String, Object> metadata() {
        return Map.of("termsVersion", VERSION, "privacyVersion", VERSION, "registrationEnabled", true,
                "draft", pages.values().stream().anyMatch(p -> p.contains("[확정 필요") || p.contains("[공개 전 확정]")));
    }
    public void validate(String terms, String privacy, boolean accepted, boolean ageConfirmed) {
        if (!VERSION.equals(terms) || !VERSION.equals(privacy))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "가입 안내가 변경되었어요. 다시 로그인해 확인해주세요.");
        if (!accepted || !ageConfirmed)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이용약관 동의와 만 14세 이상 확인이 필요해요.");
    }
}

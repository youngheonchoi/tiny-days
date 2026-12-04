package com.tinydays.backend.service.admin;

import com.tinydays.backend.entity.admin.AdminAccount;
import com.tinydays.backend.mapper.admin.AdminAccountRepository;
import com.tinydays.backend.util.animal.FormValues;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminAccountService {
    private final AdminAccountRepository repository;
    private final PasswordEncoder encoder;

    public AdminAccountService(AdminAccountRepository repository, PasswordEncoder encoder) {
        this.repository = repository;
        this.encoder = encoder;
    }

    public static String normalize(String loginId) {
        return loginId.strip().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public void bootstrap(String loginId, String password, String name) {
        if (repository.count() != 0 || (loginId.isBlank() && password.isBlank())) return;
        String normalized = normalize(loginId);
        if (!normalized.matches("[a-z0-9._-]{3,50}") || password.length() < 12
                || password.getBytes(StandardCharsets.UTF_8).length > 72 || name.isBlank() || name.length() > 80) {
            throw new IllegalStateException("초기 관리자 환경변수를 확인해주세요. 아이디 3~50자, 비밀번호 12자 이상·UTF-8 72바이트 이하, 이름 1~80자가 필요합니다.");
        }
        repository.saveAndFlush(new AdminAccount(normalized, encoder.encode(password), name.strip()));
    }

    @Transactional(readOnly = true)
    public AdminAccount get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private String passwordHash(String password) {
        if (password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new IllegalArgumentException("비밀번호는 12자 이상, UTF-8 72바이트 이하로 입력해주세요.");
        return encoder.encode(password);
    }

    @Transactional
    public UUID create(Map<String, String> form) {
        String loginId = normalize(FormValues.text(form, "loginId", "아이디", 3, 50));
        if (!loginId.matches("[a-z0-9._-]{3,50}"))
            throw new IllegalArgumentException("아이디는 영문 소문자·숫자·점·밑줄·하이픈 3~50자로 입력해주세요.");
        if (repository.existsByLoginId(loginId)) throw new IllegalArgumentException("이미 사용 중인 관리자 아이디입니다.");
        String name = FormValues.text(form, "displayName", "이름", 1, 80);
        return repository.saveAndFlush(new AdminAccount(loginId, passwordHash(form.getOrDefault("password", "")), name)).getId();
    }

    @Transactional
    public void update(UUID id, Map<String, String> form, String actor) {
        // Serialize status changes, then verify the acting DB administrator is still active.
        var accounts = repository.lockAccounts();
        if (accounts.stream().noneMatch(a -> a.getLoginId().equals(actor) && a.isActive()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var account = accounts.stream().filter(a -> a.getId().equals(id)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        long version;
        try {
            version = Long.parseLong(form.getOrDefault("version", ""));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("새로고침한 뒤 다시 저장해주세요.");
        }
        if (account.getVersion() != version) throw new IllegalArgumentException("다른 창에서 변경되었습니다. 새로고침해주세요.");
        String status = form.getOrDefault("status", "");
        if (!status.equals("ACTIVE") && !status.equals("SUSPENDED"))
            throw new IllegalArgumentException("사용 상태를 선택해주세요.");
        boolean active = status.equals("ACTIVE");
        if (!active && account.getLoginId().equals(actor))
            throw new IllegalArgumentException("현재 로그인한 관리자 본인은 중지할 수 없습니다.");
        String name = FormValues.text(form, "displayName", "이름", 1, 80);
        String password = form.getOrDefault("password", "");
        account.update(name, active, password.isEmpty() ? null : passwordHash(password));
        repository.flush();
    }

    @Transactional
    public void recordLogin(String loginId) {
        repository.findByLoginId(loginId).ifPresent(AdminAccount::recordLogin);
    }
}

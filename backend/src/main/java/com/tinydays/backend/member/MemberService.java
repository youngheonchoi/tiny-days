package com.tinydays.backend.member;
import com.tinydays.backend.animal.FormValues;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class MemberService {
    private final MemberRepository repository;
    public MemberService(MemberRepository repository) { this.repository = repository; }
    public Member get(UUID id) { return repository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)); }
    @Transactional
    public void update(UUID id, Map<String, String> form) {
        var member = get(id);
        long version;
        try { version = Long.parseLong(form.getOrDefault("version", "")); }
        catch (NumberFormatException exception) { throw new IllegalArgumentException("화면을 새로고침한 뒤 다시 저장해주세요."); }
        if (member.getVersion() != version) throw new IllegalArgumentException("다른 창에서 변경되었습니다. 새로고침해주세요.");
        String status = form.getOrDefault("status", "");
        if (!status.equals("ACTIVE") && !status.equals("SUSPENDED")) throw new IllegalArgumentException("이용 상태를 선택해주세요.");
        member.update(FormValues.text(form, "nickname", "닉네임", 1, 40), status.equals("ACTIVE"));
        repository.flush();
    }
}

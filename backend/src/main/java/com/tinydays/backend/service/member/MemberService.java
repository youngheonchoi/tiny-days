package com.tinydays.backend.service.member;

import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.member.Member;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
@Transactional(readOnly = true)
public class MemberService {
    private final MemberRepository repository;
    private final FarmRepository farms;

    public MemberService(MemberRepository repository, FarmRepository farms) {
        this.repository = repository;
        this.farms = farms;
    }

    public Member get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public Optional<Farm> getFarm(UUID id) {
        return farms.findByMemberId(id);
    }

    @Transactional
    public void update(UUID id, Map<String, String> form) {
        var member = get(id);
        long version;
        try {
            version = Long.parseLong(form.getOrDefault("version", ""));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("화면을 새로고침한 뒤 다시 저장해주세요.");
        }
        if (member.getVersion() != version) throw new IllegalArgumentException("다른 창에서 변경되었습니다. 새로고침해주세요.");
        String status = form.getOrDefault("status", "");
        if (!status.equals("ACTIVE") && !status.equals("SUSPENDED"))
            throw new IllegalArgumentException("이용 상태를 선택해주세요.");
        var farm = farms.findByMemberId(id);
        if (farm.isPresent()) {
            long farmVersion;
            try {
                farmVersion = Long.parseLong(form.getOrDefault("farmVersion", ""));
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("화면을 새로고침한 뒤 다시 저장해주세요.");
            }
            if (farm.get().getVersion() != farmVersion) throw new IllegalArgumentException("다른 창에서 변경되었습니다. 새로고침해주세요.");
            String name = form.getOrDefault("farmName", "").strip();
            if (!farm.get().getName().equals(name) && farms.existsByNameAndIdNot(name, farm.get().getId())) {
                throw new IllegalArgumentException("이미 사용 중인 농장명입니다.");
            }
            farm.get().rename(name);
        } else if (!form.getOrDefault("farmName", "").isBlank()) {
            throw new IllegalArgumentException("사용자가 농장을 생성한 후 이름을 수정할 수 있습니다.");
        }
        member.update(member.getNickname(), status.equals("ACTIVE"));
        repository.flush();
    }
}

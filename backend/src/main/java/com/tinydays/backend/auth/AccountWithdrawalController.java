package com.tinydays.backend.auth;

import com.tinydays.backend.member.MemberRepository;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AccountWithdrawalController {
    private final MemberRepository members;
    private final JdbcTemplate jdbc;
    public AccountWithdrawalController(MemberRepository members,JdbcTemplate jdbc) { this.members=members; this.jdbc=jdbc; }
    public record Request(String confirmation) {}
    @PostMapping("/api/client/me/withdraw")
    @Transactional
    public ResponseEntity<Void> withdraw(Authentication authentication,@RequestBody Request request) {
        if(!"회원탈퇴".equals(request.confirmation())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"회원탈퇴를 정확히 입력해주세요.");
        UUID memberId=(UUID)authentication.getPrincipal();
        members.lockById(memberId).filter(m->m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        // Personal daily selections cascade from these headers; preserve other members' selections.
        jdbc.update("delete from gm_shelter_visitor_day where member_id=?",memberId);
        jdbc.update("delete from gm_shelter_intake_day where member_id=?",memberId);
        // Preserve animals already entrusted to the shelter, but remove the former owner's traces.
        jdbc.update("delete from gm_animal_evolution where farm_animal_id in (select a.farm_animal_id from gm_farm_animal a join gm_farm f on f.farm_id=a.farm_id where f.member_id=?)",memberId);
        jdbc.update("update gm_shelter_intake set reason='새 가족을 기다리고 있어요.',version=version+1 where farm_animal_id in (select a.farm_animal_id from gm_farm_animal a join gm_farm f on f.farm_id=a.farm_id where f.member_id=? and a.sheltered=true)",memberId);
        jdbc.update("update gm_farm_animal set farm_id=null,custom_name=null,toy_item_id=null,fullness=100,health=100,intimacy=0,last_pet_dtm=null,state_check_dtm=CURRENT_TIMESTAMP,daily_state_check_dtm=CURRENT_TIMESTAMP,reg_dtm=CURRENT_TIMESTAMP where sheltered=true and farm_id in (select farm_id from gm_farm where member_id=?)",memberId);
        // Deleting the farm also deletes its experience, grade, and gift progress/reward state.
        // All remaining farm-owned rows have cascading foreign keys. Do not delete global catalogs.
        jdbc.update("delete from gm_farm where member_id=?",memberId);
        jdbc.update("delete from mb_member_session where member_id=?",memberId);
        jdbc.update("delete from mb_member_social where member_id=?",memberId);
        jdbc.update("delete from mb_member where member_id=?",memberId);
        return ResponseEntity.noContent().build();
    }
}

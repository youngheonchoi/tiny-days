package com.tinydays.backend.service.auth;

import org.springframework.stereotype.Service;

import com.tinydays.backend.mapper.auth.AccountWithdrawalMapper;
import com.tinydays.backend.mapper.member.MemberRepository;

import java.util.*;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountWithdrawalService {
    private final MemberRepository members;
    private final AccountWithdrawalMapper mapper;

    public AccountWithdrawalService(MemberRepository members, AccountWithdrawalMapper mapper) {
        this.members = members;
        this.mapper = mapper;
    }

    @Transactional
    public void withdraw(UUID memberId, String confirmation) {
        if (!"회원탈퇴".equals(confirmation))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "회원탈퇴를 정확히 입력해주세요.");
        members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        // Personal daily selections cascade from these headers; preserve other members' selections.
        mapper.deleteVisitorDays(memberId);
        mapper.deleteIntakeDays(memberId);
        // Preserve animals already entrusted to the shelter, but remove the former owner's traces.
        mapper.deleteEvolutionHistory(memberId);
        mapper.deleteWalkHistory(memberId);
        mapper.anonymizeIntakeReasons(memberId);
        mapper.detachShelteredAnimals(memberId);
        // Farm cascade deletes experience, grade, basket schedule and pending/opened baskets.
        // All remaining farm-owned rows have cascading foreign keys. Do not delete global catalogs.
        mapper.deleteFarm(memberId);
        mapper.revokeSessions(memberId);
        mapper.deleteSocialIdentities(memberId);
        mapper.deleteAgreements(memberId);
        mapper.deleteMember(memberId);
    }
}

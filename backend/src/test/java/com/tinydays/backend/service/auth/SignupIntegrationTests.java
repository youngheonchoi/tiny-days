package com.tinydays.backend.service.auth;

import com.tinydays.backend.mapper.member.MemberRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SignupIntegrationTests {
    @Autowired DesktopLoginService login;
    @Autowired ClientAccountService accounts;
    @Autowired AccountWithdrawalService withdrawal;
    @Autowired com.tinydays.backend.service.farm.AnimalBasketService baskets;
    @Autowired MemberRepository members;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @MockitoSpyBean LegalPolicyService policies;
    static final String PROOF = "a".repeat(43);
    static final String VERSION = LegalPolicyService.VERSION;

    @BeforeEach void publishedPolicies() {
        var published = new LegalPolicyService(Map.of("privacy", "확정 방침", "terms", "확정 약관"));
        doReturn(published.metadata()).when(policies).metadata();
        doAnswer(call -> { published.validate(call.getArgument(0), call.getArgument(1), call.getArgument(2), call.getArgument(3)); return null; })
                .when(policies).validate(any(), any(), anyBoolean(), anyBoolean());
    }

    OidcUser user(String subject) {
        return new DefaultOidcUser(List.of(), new OidcIdToken("test-token", Instant.now(), Instant.now().plusSeconds(300),
                Map.of("iss", "https://accounts.google.com", "sub", subject, "email", "signup-" + subject + "@example.com", "email_verified", true)));
    }
    UUID attempt(OidcUser user) {
        UUID id = login.create(ClientAccountService.hash(PROOF));
        login.begin(id); login.completeGoogle(id, user); return id;
    }
    UUID member(OidcUser user) { return accounts.existingGoogleMember(accounts.verifiedIdentity(user)); }
    int agreements(UUID member) { return jdbc.queryForObject("select count(*) from mb_member_agreement where member_id=?", Integer.class, member); }

    @Test void loginStartIsLimitedWithoutBlockingPollingOrTrustingSpoofedHeaders() throws Exception {
        String address = "192.0.2.60";
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/client/login-attempts")
                    .with(request -> { request.setRemoteAddr(address); return request; })
                    .contentType("application/json").content("{\"challenge\":\"" + ClientAccountService.hash(PROOF) + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.attemptId").exists());
        }
        mvc.perform(post("/api/client/login-attempts")
                .with(request -> { request.setRemoteAddr(address); return request; })
                .header("X-Forwarded-For", "192.0.2.99").header("X-Real-IP", "192.0.2.98")
                .contentType("application/json").content("{\"challenge\":\"" + ClientAccountService.hash(PROOF) + "\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.message").value("로그인 요청이 많아요. 잠시 후 다시 시도해주세요."));
        mvc.perform(post("/api/client/login-attempts")
                .with(request -> { request.setRemoteAddr("192.0.2.61"); return request; })
                .contentType("application/json").content("{\"challenge\":\"" + ClientAccountService.hash(PROOF) + "\"}"))
                .andExpect(status().isOk());
        UUID pending = login.create(ClientAccountService.hash(PROOF));
        for (int i = 0; i < 12; i++) {
            mvc.perform(post("/api/client/login-attempts/" + pending + "/exchange")
                    .with(request -> { request.setRemoteAddr(address); return request; })
                    .contentType("application/json").content("{\"verifier\":\"" + PROOF + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.pending").value(true));
        }
        mvc.perform(post("/api/client/login-attempts/" + pending + "/cancel")
                .with(request -> { request.setRemoteAddr(address); return request; })
                .contentType("application/json").content("{\"verifier\":\"" + PROOF + "\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/client/policies").with(request -> { request.setRemoteAddr(address); return request; }))
                .andExpect(status().isOk());
        mvc.perform(get("/api/client/me").with(request -> { request.setRemoteAddr(address); return request; }))
                .andExpect(status().isUnauthorized());
    }

    @Test void oauthDoesNotCreateAccountUntilValidatedAcceptanceAndProof() throws Exception {
        var user = user(UUID.randomUUID().toString()); UUID id = attempt(user);
        assertThat(member(user)).isNull();
        mvc.perform(post("/api/client/login-attempts/" + id + "/exchange").contentType("application/json").content("{\"verifier\":\"" + PROOF + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.signupRequired").value(true)).andExpect(jsonPath("$.token").doesNotExist());
        for (String body : List.of(
                "{\"verifier\":\"" + PROOF + "\",\"termsVersion\":\"" + VERSION + "\",\"privacyVersion\":\"" + VERSION + "\",\"ageConfirmed\":true}",
                "{\"verifier\":\"" + PROOF + "\",\"termsVersion\":\"" + VERSION + "\",\"privacyVersion\":\"" + VERSION + "\",\"termsAccepted\":true}")) {
            mvc.perform(post("/api/client/login-attempts/" + id + "/register").contentType("application/json").content(body)).andExpect(status().isBadRequest());
            assertThat(member(user)).isNull();
        }
        assertThatThrownBy(() -> login.register(id, "b".repeat(43), VERSION, VERSION, true, true)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> login.register(id, PROOF, "old", VERSION, true, true)).isInstanceOf(ResponseStatusException.class);
        assertThat(member(user)).isNull();
        var result = login.register(id, PROOF, VERSION, VERSION, true, true);
        UUID member = member(user); assertThat(member).isNotNull(); assertThat(agreements(member)).isEqualTo(1);
        assertThat(accounts.authenticate((String) result.get("token"))).isEqualTo(member);
        assertThat(jdbc.queryForObject("select terms_version from mb_member_agreement where member_id=?", String.class, member)).isEqualTo(VERSION);
        assertThatThrownBy(() -> login.register(id, PROOF, VERSION, VERSION, true, true)).isInstanceOf(ResponseStatusException.class);
        assertThat(agreements(member)).isEqualTo(1);
    }

    @Test void cancelAndExpiryLeaveNoAccountAndCannotBeReused() throws Exception {
        var user = user(UUID.randomUUID().toString()); UUID id = attempt(user);
        assertThatThrownBy(() -> login.cancel(id, "b".repeat(43))).isInstanceOf(ResponseStatusException.class);
        mvc.perform(post("/api/client/login-attempts/" + id + "/cancel").contentType("application/json").content("{\"verifier\":\"" + PROOF + "\"}"))
                .andExpect(status().isNoContent());
        assertThatThrownBy(() -> login.register(id, PROOF, VERSION, VERSION, true, true)).isInstanceOf(ResponseStatusException.class);
        assertThat(member(user)).isNull();
        UUID expired = attempt(user);
        var field = DesktopLoginService.class.getDeclaredField("attempts"); field.setAccessible(true);
        Object entry = ((Map<?, ?>) field.get(login)).get(expired);
        var expires = entry.getClass().getDeclaredField("expires"); expires.setAccessible(true); expires.set(entry, Instant.now().minusSeconds(1));
        login.purge();
        assertThatThrownBy(() -> login.register(expired, PROOF, VERSION, VERSION, true, true)).isInstanceOf(ResponseStatusException.class);
        assertThat(member(user)).isNull();
    }

    @Test void withdrawalDeletesAgreementAndSessionsPreservesOtherMemberAndAllowsEmptyReregistration() {
        var first = user(UUID.randomUUID().toString()); var other = user(UUID.randomUUID().toString());
        String token = (String) login.register(attempt(first), PROOF, VERSION, VERSION, true, true).get("token");
        UUID id = member(first);
        accounts.createFarm(id,Map.of("name","첫농장"));
        var drop=baskets.visit(id);
        baskets.collect(id,com.tinydays.backend.service.farm.AnimalBasketService.sourceId(drop.arrivalAt()));
        UUID oldFarm=jdbc.queryForObject("select farm_id from gm_farm where member_id=?",UUID.class,id);
        login.register(attempt(other), PROOF, VERSION, VERSION, true, true); UUID otherId = member(other);
        withdrawal.withdraw(id, "회원탈퇴");
        assertThat(agreements(id)).isZero(); assertThat(members.existsById(id)).isFalse(); assertThat(agreements(otherId)).isEqualTo(1);
        assertThatThrownBy(() -> accounts.authenticate(token)).isInstanceOf(ResponseStatusException.class);
        login.register(attempt(first), PROOF, VERSION, VERSION, true, true);
        for(String table:List.of("gm_basket_schedule","gm_animal_basket"))
            assertThat(jdbc.queryForObject("select count(*) from "+table+" where farm_id=?",Integer.class,oldFarm)).isZero();
        UUID fresh = member(first); assertThat(fresh).isNotEqualTo(id); assertThat(agreements(fresh)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from gm_farm where member_id=?", Integer.class, fresh)).isZero();
        accounts.createFarm(fresh,Map.of("name","다시시작농장"));
        assertThat(jdbc.queryForObject("select points from gm_farm where member_id=?", Long.class, fresh)).isZero();
        assertThat(baskets.visit(fresh).first()).isTrue();
        assertThat(baskets.visit(fresh).baskets()).isEmpty();
    }

    @Test void memberDeletionFailureRollsBackAgreementDeletionAndSessionRevocation() {
        var user = user(UUID.randomUUID().toString());
        String token = (String) login.register(attempt(user), PROOF, VERSION, VERSION, true, true).get("token"); UUID id = member(user);
        jdbc.execute("create table signup_withdrawal_guard(member_id uuid references mb_member(member_id))");
        try {
            jdbc.update("insert into signup_withdrawal_guard values(?)", id);
            assertThatThrownBy(() -> withdrawal.withdraw(id, "회원탈퇴")).isInstanceOf(Exception.class);
            assertThat(agreements(id)).isEqualTo(1); assertThat(accounts.authenticate(token)).isEqualTo(id);
        } finally { jdbc.execute("drop table signup_withdrawal_guard"); }
    }

    @Test void agreementFailureRollsBackNewMemberAndGoogleIdentity() {
        var user = user(UUID.randomUUID().toString()); UUID id = attempt(user);
        doNothing().when(policies).validate("rollback-test", VERSION, true, true);
        jdbc.execute("alter table mb_member_agreement add constraint signup_test_guard check (terms_version <> 'rollback-test')");
        try {
            assertThatThrownBy(() -> login.register(id, PROOF, "rollback-test", VERSION, true, true)).isInstanceOf(Exception.class);
            assertThat(member(user)).isNull();
            assertThat(jdbc.queryForObject("select count(*) from mb_member where email=?", Integer.class, user.getEmail())).isZero();
        } finally { jdbc.execute("alter table mb_member_agreement drop constraint signup_test_guard"); }
        login.register(id, PROOF, VERSION, VERSION, true, true); assertThat(agreements(member(user))).isEqualTo(1);
    }

    @Test void signupWaitsForChosenFarmNameAndResumesAfterLoggingInAgain() {
        var user = user(UUID.randomUUID().toString());
        login.register(attempt(user), PROOF, VERSION, VERSION, true, true);
        UUID id = member(user);
        assertThat(accounts.profile(id).get("farmName")).isNull();
        assertThat(jdbc.queryForObject("select count(*) from gm_farm where member_id=?", Integer.class, id)).isZero();
        login.exchange(attempt(user), PROOF);
        assertThat(accounts.profile(id).get("farmName")).isNull();
        assertThat(accounts.createFarm(id, Map.of("name", "내가정한이름")).get("farmName")).isEqualTo("내가정한이름");
        assertThat(accounts.createFarm(id, Map.of("name", "중복생성")).get("farmName")).isEqualTo("내가정한이름");
        assertThat(jdbc.queryForObject("select count(*) from gm_farm where member_id=?", Integer.class, id)).isEqualTo(1);
        assertThat(baskets.visit(id).first()).isTrue();
        assertThat(baskets.visit(id).baskets()).isEmpty();
    }

    @Test void existingAccountSignsInWithoutCreatingAnotherAgreement() {
        var user = user(UUID.randomUUID().toString()); login.register(attempt(user), PROOF, VERSION, VERSION, true, true);
        UUID id = member(user); var result = login.exchange(attempt(user), PROOF);
        assertThat(result.get("signupRequired")).isNull(); assertThat(accounts.authenticate((String) result.get("token"))).isEqualTo(id);
        assertThat(agreements(id)).isEqualTo(1);
    }
}

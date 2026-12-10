package com.tinydays.backend.coupon;

import com.tinydays.backend.entity.member.Member;
import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.auth.MemberSocial;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.mapper.farm.*;
import com.tinydays.backend.mapper.auth.MemberSocialRepository;
import com.tinydays.backend.mapper.coupon.CouponMapper;
import com.tinydays.backend.service.coupon.*;
import com.tinydays.backend.service.auth.*;
import com.tinydays.backend.service.world.WorldAssetService;
import com.tinydays.backend.storage.AnimalAssetStorage;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:tinydays_coupons;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CouponIntegrationTests {
    @Autowired CouponService service;
    @Autowired CouponMapper mapper;
    @Autowired CouponRateLimiter limiter;
    @Autowired MemberRepository members;
    @Autowired FarmRepository farms;
    @Autowired FarmInventoryRepository inventory;
    @Autowired MemberSocialRepository socials;
    @Autowired ClientAccountService accounts;
    @Autowired AccountWithdrawalService withdrawal;
    @Autowired WorldAssetService world;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired com.tinydays.backend.mapper.admin.AdminAccountRepository admins;
    @MockitoBean AnimalAssetStorage storage;

    private record User(UUID id,UUID farm,String token) {}
    private User account(boolean withFarm) {
        var member=members.saveAndFlush(new Member(UUID.randomUUID()+"@example.com","쿠폰농장주"));
        UUID farm=withFarm?farms.saveAndFlush(new Farm(member.getId(),UUID.randomUUID().toString().substring(0,8))).getId():null;
        return new User(member.getId(),farm,accounts.issueSession(member.getId()));
    }
    private UUID item(String section) {
        return world.create(section,Map.of("code","test_"+UUID.randomUUID(),"name","보상"+section,"active","true"));
    }
    private Map<String,String> form() {
        return new HashMap<>(Map.of("code","TEST_"+UUID.randomUUID().toString().substring(0,12),"name","쿠폰 테스트","points","100"));
    }
    private UUID coupon(Map<String,String> form) { return service.create(form); }
    private String code(UUID id) { return mapper.get(id).code(); }
    private long points(User user) { return farms.findByMemberId(user.id()).orElseThrow().getPoints(); }
    private long quantity(User user,UUID item) { return inventory.findByFarmIdAndWorldAssetId(user.farm(),item).map(i -> i.getQuantity()).orElse(0L); }

    @Test void grantsOnlyPointsAndBagItemsAtomicallyAndRejectsSecondUse() {
        var user=account(true); var other=account(true);
        UUID decoration=item("structures"),floor=item("maps"),toy=item("toys");
        var values=form(); values.put("quantity_"+decoration,"2"); values.put("quantity_"+floor,"1"); values.put("quantity_"+toy,"3");
        UUID id=coupon(values);
        var receipt=service.redeem(user.id()," "+code(id).toLowerCase(Locale.ROOT)+" ");
        assertThat(receipt.points()).isEqualTo("100"); assertThat(receipt.items()).hasSize(3);
        assertThat(points(user)).isEqualTo(100); assertThat(quantity(user,decoration)).isEqualTo(2);
        assertThat(quantity(user,floor)).isEqualTo(1); assertThat(quantity(user,toy)).isEqualTo(3);
        assertThat(farms.findByMemberId(user.id()).orElseThrow().getTotalEarnedPoints()).isEqualTo(100);
        assertThat(farms.findByMemberId(user.id()).orElseThrow().getExperiencePoints()).isZero();
        assertThatThrownBy(() -> service.redeem(user.id(),code(id))).hasMessageContaining("이미 사용");
        service.redeem(other.id(),code(id)); assertThat(mapper.get(id).usedCount()).isEqualTo(2);
        assertThat(points(user)).isEqualTo(100); assertThat(points(other)).isEqualTo(100);
    }
    @Test void addsToExistingDecorationAndToyStocks() {
        var user=account(true); UUID item=item("toys"); var values=form(); values.put("quantity_"+item,"3");
        UUID a=coupon(values); var next=form(); next.put("quantity_"+item,"2"); UUID b=coupon(next);
        service.redeem(user.id(),code(a)); service.redeem(user.id(),code(b));
        assertThat(quantity(user,item)).isEqualTo(5);
    }
    @Test void sameMemberConcurrentRequestsGiveOneRewardAndOneReceipt() throws Exception {
        var user=account(true); UUID id=coupon(form()); var start=new CountDownLatch(1);
        try (var pool=Executors.newFixedThreadPool(4)) {
            var calls=new ArrayList<Future<Boolean>>();
            for(int i=0;i<4;i++) calls.add(pool.submit(() -> { start.await(); try { service.redeem(user.id(),code(id)); return true; } catch(ResponseStatusException e) { return false; } }));
            start.countDown(); int success=0; for(var call:calls) if(call.get(20,TimeUnit.SECONDS)) success++;
            assertThat(success).isEqualTo(1);
        }
        assertThat(points(user)).isEqualTo(100); assertThat(mapper.get(id).usedCount()).isEqualTo(1);
    }
    @Test void globalLimitIsSerializedAcrossMembers() throws Exception {
        var a=account(true); var b=account(true); var values=form(); values.put("maxUses","1"); UUID id=coupon(values);
        var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var calls=new ArrayList<Future<Boolean>>();
            for(var user:List.of(a,b)) calls.add(pool.submit(() -> {start.await(); try {service.redeem(user.id(),code(id));return true;}catch(ResponseStatusException e){return false;}}));
            start.countDown(); int success=0;for(var call:calls)if(call.get(20,TimeUnit.SECONDS))success++;
            assertThat(success).isEqualTo(1);
        }
        assertThat(points(a)+points(b)).isEqualTo(100); assertThat(mapper.get(id).usedCount()).isEqualTo(1);
    }
    @Test void validatesCodePeriodRewardsAndUniqueCodesBeforeIssuing() {
        var empty=form(); empty.put("points","0"); assertThatThrownBy(() -> coupon(empty)).hasMessageContaining("하나 이상");
        var bad=form(); bad.put("quantity_"+UUID.randomUUID(),"1"); assertThatThrownBy(() -> coupon(bad)).hasMessageContaining("등록된");
        var floor=form();floor.put("quantity_"+item("maps"),"2");assertThatThrownBy(() -> coupon(floor)).hasMessageContaining("바닥");
        var period=form(); period.put("startsAt","2030-01-02T00:00");period.put("expiresAt","2030-01-01T00:00");assertThatThrownBy(() -> coupon(period)).hasMessageContaining("종료");
        var values=form(); UUID id=coupon(values); values.put("code",code(id).toLowerCase(Locale.ROOT)); assertThatThrownBy(() -> coupon(values)).hasMessageContaining("이미 발급");
        var invalid=form();invalid.put("code","BASKET!한글");assertThatThrownBy(() -> coupon(invalid)).isInstanceOf(IllegalArgumentException.class);
        var negative=form();negative.put("points","-1");assertThatThrownBy(() -> coupon(negative)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void unavailableCouponsNeverConsumeOrGrantRewards() {
        var user=account(true); var future=form();future.put("startsAt","2099-01-01T00:00"); UUID a=coupon(future);
        var past=form();past.put("expiresAt","2000-01-01T00:00");UUID b=coupon(past);
        UUID c=coupon(form());service.setActive(c,Map.of("version","0","active","false"));
        for(UUID id:List.of(a,b,c)) {assertThatThrownBy(() -> service.redeem(user.id(),code(id))).isInstanceOf(ResponseStatusException.class);assertThat(mapper.redeemed(user.id(),id)).isFalse();assertThat(mapper.get(id).usedCount()).isZero();}
        assertThatThrownBy(() -> service.redeem(user.id(),"MISSING_CODE")).hasMessageContaining("쿠폰번호");assertThat(points(user)).isZero();
    }
    @Test void ownedFloorOrInactiveRewardRollsBackWholeCoupon() {
        var user=account(true); UUID floor=item("maps"),toy=item("toys"); var first=form();first.put("quantity_"+floor,"1");
        service.redeem(user.id(),code(coupon(first)));
        var second=form();second.put("quantity_"+floor,"1");second.put("quantity_"+toy,"3");UUID id=coupon(second);
        assertThatThrownBy(() -> service.redeem(user.id(),code(id))).hasMessageContaining("이미 보유");
        assertThat(quantity(user,toy)).isZero();assertThat(points(user)).isEqualTo(100);assertThat(mapper.redeemed(user.id(),id)).isFalse();
        var third=form();third.put("quantity_"+toy,"1");UUID inactive=coupon(third);jdbc.update("update gm_item set active=false where item_id=?",toy);
        assertThatThrownBy(() -> service.redeem(user.id(),code(inactive))).hasMessageContaining("보상을 확인");assertThat(points(user)).isEqualTo(100);
    }
    @Test void failureWritingReceiptRollsBackPointsInventoryAndCount() {
        var user=account(true);UUID toy=item("toys");var values=form();values.put("quantity_"+toy,"4");UUID id=coupon(values);
        jdbc.execute("alter table mb_coupon_redemption add constraint coupon_failure_guard check (coupon_id <> '"+id+"')");
        try {assertThatThrownBy(() -> service.redeem(user.id(),code(id))).isInstanceOf(Exception.class);}
        finally {jdbc.execute("alter table mb_coupon_redemption drop constraint coupon_failure_guard");}
        assertThat(points(user)).isZero();assertThat(quantity(user,toy)).isZero();assertThat(mapper.get(id).usedCount()).isZero();assertThat(mapper.redeemed(user.id(),id)).isFalse();
        service.redeem(user.id(),code(id));assertThat(points(user)).isEqualTo(100);
    }
    @Test void overflowRollsBackInventoryAndKeepsCouponUnused() {
        var user=account(true);UUID toy=item("toys");var values=form();values.put("quantity_"+toy,"4");UUID id=coupon(values);
        jdbc.update("update gm_farm set points=?,total_earned_points=? where farm_id=?",Long.MAX_VALUE,Long.MAX_VALUE,user.farm());
        assertThatThrownBy(() -> service.redeem(user.id(),code(id))).hasMessageContaining("한도");assertThat(quantity(user,toy)).isZero();assertThat(mapper.get(id).usedCount()).isZero();
    }
    @Test void anonymousExpiredAndSuspendedSessionsCannotRedeemOrChooseAnotherMember() throws Exception {
        var user=account(true);var other=account(true);UUID id=coupon(form());String body="{\"code\":\""+code(id)+"\",\"memberId\":\""+other.id()+"\"}";
        mvc.perform(post("/api/client/me/coupons").contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/client/me/coupons").header("Authorization","Bearer "+user.token()).contentType("application/json").content(body)).andExpect(status().isOk());
        assertThat(points(user)).isEqualTo(100);assertThat(points(other)).isZero();
        jdbc.update("update mb_member_session set expires_dtm=TIMESTAMP WITH TIME ZONE '2000-01-01 00:00:00+00' where member_id=?",user.id());
        mvc.perform(post("/api/client/me/coupons").header("Authorization","Bearer "+user.token()).contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        jdbc.update("update mb_member set active=false where member_id=?",other.id());
        mvc.perform(post("/api/client/me/coupons").header("Authorization","Bearer "+other.token()).contentType("application/json").content(body)).andExpect(status().isUnauthorized());
    }
    @Test void noFarmAccountCannotConsumeCouponButCanWithdraw() {
        var user=account(false);UUID id=coupon(form());assertThatThrownBy(() -> service.redeem(user.id(),code(id))).hasMessageContaining("농장을 만든");
        assertThat(mapper.redeemed(user.id(),id)).isFalse();withdrawal.withdraw(user.id(),"회원탈퇴");assertThat(members.existsById(user.id())).isFalse();
    }
    @Test void withdrawalDeletesOnlyPersonalReceiptsAndAllowsFreshGoogleReregistration() {
        var user=account(true);var other=account(true);UUID toy=item("toys");var values=form();values.put("quantity_"+toy,"2");UUID id=coupon(values);
        String subject=UUID.randomUUID().toString();socials.saveAndFlush(new MemberSocial(user.id(),subject));
        service.redeem(user.id(),code(id));service.redeem(other.id(),code(id));String second=accounts.issueSession(user.id());
        assertThatThrownBy(() -> withdrawal.withdraw(user.id(),"wrong")).isInstanceOf(ResponseStatusException.class);
        withdrawal.withdraw(user.id(),"회원탈퇴");
        assertThat(mapper.redeemed(user.id(),id)).isFalse();assertThat(mapper.redeemed(other.id(),id)).isTrue();assertThat(mapper.get(id).usedCount()).isEqualTo(2);
        assertThat(quantity(other,toy)).isEqualTo(2);assertThat(jdbc.queryForObject("select count(*) from gm_coupon_reward where coupon_id=?",Long.class,id)).isEqualTo(1);
        assertThatThrownBy(() -> accounts.authenticate(second)).isInstanceOf(ResponseStatusException.class);assertThatThrownBy(() -> accounts.authenticate(user.token())).isInstanceOf(ResponseStatusException.class);
        UUID fresh=accounts.googleLogin(new org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser(List.of(),new org.springframework.security.oauth2.core.oidc.OidcIdToken("test",java.time.Instant.now(),java.time.Instant.now().plusSeconds(60),Map.of("iss","https://accounts.google.com","sub",subject,"email","fresh@example.com","email_verified",true))));
        assertThat(fresh).isNotEqualTo(user.id());assertThat(farms.findByMemberId(fresh)).isEmpty();assertThat(mapper.redeemed(fresh,id)).isFalse();
        farms.saveAndFlush(new Farm(fresh,"새쿠폰농장"));service.redeem(fresh,code(id));assertThat(mapper.get(id).usedCount()).isEqualTo(3);
    }
    @Test void withdrawalFailureRestoresReceiptsSessionsAndRewards() {
        var user=account(true);UUID id=coupon(form());service.redeem(user.id(),code(id));
        jdbc.execute("create table coupon_withdraw_guard(member_id uuid references mb_member(member_id))");
        try {jdbc.update("insert into coupon_withdraw_guard values(?)",user.id());assertThatThrownBy(() -> withdrawal.withdraw(user.id(),"회원탈퇴")).isInstanceOf(Exception.class);}
        finally {jdbc.execute("drop table coupon_withdraw_guard");}
        assertThat(mapper.redeemed(user.id(),id)).isTrue();assertThat(points(user)).isEqualTo(100);assertThat(accounts.authenticate(user.token())).isEqualTo(user.id());assertThat(mapper.get(id).usedCount()).isEqualTo(1);
    }
    @Test void couponAndWithdrawalUseSameMemberLock() throws Exception {
        var user=account(true);UUID id=coupon(form());var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var redeem=pool.submit(() -> {start.await();try {service.redeem(user.id(),code(id));}catch(ResponseStatusException ignored){} return true;});
            var remove=pool.submit(() -> {start.await();withdrawal.withdraw(user.id(),"회원탈퇴");return true;});
            start.countDown();redeem.get(20,TimeUnit.SECONDS);remove.get(20,TimeUnit.SECONDS);
        }
        assertThat(members.existsById(user.id())).isFalse();assertThat(mapper.redeemed(user.id(),id)).isFalse();assertThat(farms.findByMemberId(user.id())).isEmpty();
    }
    @Test void couponItemsCannotBeDeletedAndBadForeignKeysAreRejected() {
        UUID item=item("structures");var values=form();values.put("quantity_"+item,"1");UUID id=coupon(values);
        assertThatThrownBy(() -> world.delete("structures",item)).hasMessageContaining("쿠폰 보상");
        assertThatThrownBy(() -> jdbc.update("insert into gm_coupon_reward values(?,?,?,?)",id,item,"TOY",1)).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> jdbc.update("insert into mb_coupon_redemption(member_id,coupon_id) values(?,?)",UUID.randomUUID(),id)).isInstanceOf(Exception.class);
    }
    @Test void adminPagesRequireAdminAndCsrfAndSupportIssuanceAndStatus() throws Exception {
        admins.saveAndFlush(new com.tinydays.backend.entity.admin.AdminAccount("admin","unused-test-hash","쿠폰관리자"));
        UUID toy=item("toys");
        mvc.perform(get("/admin/coupons")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin/coupons/new").with(user("admin").roles("ADMIN"))).andExpect(status().isOk()).andExpect(content().string(containsString("공용 쿠폰번호")));
        mvc.perform(post("/admin/coupons").with(user("admin").roles("ADMIN")).param("code","PUBLIC2026").param("name","공개 선물").param("points","10")).andExpect(status().isForbidden());
        var response=mvc.perform(post("/admin/coupons").with(user("admin").roles("ADMIN")).with(csrf()).param("code","PUBLIC2026").param("name","공개 선물").param("points","10").param("quantity_"+toy,"2"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse();
        String route=response.getRedirectedUrl();UUID id=UUID.fromString(route.substring(route.lastIndexOf('/')+1));
        var recipient=account(true);service.redeem(recipient.id(),code(id));
        mvc.perform(get(route).with(user("admin").roles("ADMIN"))).andExpect(status().isOk()).andExpect(content().string(containsString("PUBLIC2026"))).andExpect(content().string(containsString("쿠폰농장주")));
        mvc.perform(get("/admin/coupons").with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
        mvc.perform(post(route+"/status").with(user("admin").roles("ADMIN")).with(csrf()).param("version","0").param("active","false")).andExpect(status().is3xxRedirection());
        assertThat(mapper.get(id).active()).isFalse();
        assertThatThrownBy(() -> service.setActive(id,Map.of("version","0","active","true"))).hasMessageContaining("다른 창");
        service.setActive(id,Map.of("version","1","active","true"));assertThat(mapper.get(id).active()).isTrue();
    }
    @Test void repeatedCouponGuessesAreLimitedPerMember() throws Exception {
        var user=account(true);
        for(int i=0;i<10;i++) mvc.perform(post("/api/client/me/coupons").header("Authorization","Bearer "+user.token()).contentType("application/json").content("{\"code\":\"MISSING_CODE\"}")).andExpect(status().isNotFound());
        mvc.perform(post("/api/client/me/coupons").header("Authorization","Bearer "+user.token()).contentType("application/json").content("{\"code\":\"MISSING_CODE\"}")).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After","60"));
        var other=account(true);mvc.perform(post("/api/client/me/coupons").header("Authorization","Bearer "+other.token()).contentType("application/json").content("{\"code\":\"MISSING_CODE\"}")).andExpect(status().isNotFound());
        withdrawal.withdraw(user.id(),"회원탈퇴");limiter.check(user.id()); // Successful withdrawal also forgets the transient rate limit.
    }
}

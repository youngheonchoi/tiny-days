package com.tinydays.backend.mapper.auth;

import java.util.*;
import java.time.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccountWithdrawalMapper {
    private final JdbcTemplate jdbc;

    public AccountWithdrawalMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int deleteVisitorDays(UUID memberId) {
        return jdbc.update("delete from gm_shelter_visitor_day where member_id=?", memberId);
    }

    public void deleteFriendData(UUID memberId) {
        // Gifts already transferred belong to the recipient. Retain their receipts and limits.
        jdbc.update("update gm_friend_gift set sender_id=null where sender_id=?", memberId);
        jdbc.update("update mb_friend_news set actor_id=null,animal_name=null where actor_id=?", memberId);
        jdbc.update("delete from mb_friend_news where recipient_id=?", memberId);
        jdbc.update("delete from gm_friend_gift where recipient_id=?", memberId);
        jdbc.update("delete from mb_friend_daily where actor_id=? or target_id=?", memberId,memberId);
        jdbc.update("delete from mb_friend_pair where member_a=? or member_b=?", memberId,memberId);
        jdbc.update("delete from mb_friend_code where member_id=?", memberId);
    }

    public int deleteIntakeDays(UUID memberId) {
        return jdbc.update("delete from gm_shelter_intake_day where member_id=?", memberId);
    }

    public int deleteEvolutionHistory(UUID memberId) {
        return jdbc.update("delete from gm_animal_evolution where farm_animal_id in (select a.farm_animal_id from gm_farm_animal a join gm_farm f on f.farm_id=a.farm_id where f.member_id=?)", memberId);
    }

    public int deleteWalkHistory(UUID memberId) {
        return jdbc.update("delete from gm_animal_walk where farm_id in (select farm_id from gm_farm where member_id=?)",memberId);
    }

    public int anonymizeIntakeReasons(UUID memberId) {
        return jdbc.update("update gm_shelter_intake set reason='새 가족을 기다리고 있어요.',version=version+1 where farm_animal_id in (select a.farm_animal_id from gm_farm_animal a join gm_farm f on f.farm_id=a.farm_id where f.member_id=? and a.sheltered=true)", memberId);
    }

    public int detachShelteredAnimals(UUID memberId) {
        return jdbc.update("update gm_farm_animal set farm_id=null,custom_name=null,toy_item_id=null,walk_end_dtm=null,walk_fullness_cost=null,walk_intimacy_gain=null,fullness=100,health=100,intimacy=0,last_pet_dtm=null,state_check_dtm=CURRENT_TIMESTAMP,daily_state_check_dtm=CURRENT_TIMESTAMP,reg_dtm=CURRENT_TIMESTAMP where sheltered=true and farm_id in (select farm_id from gm_farm where member_id=?)", memberId);
    }

    public int deleteFarm(UUID memberId) {
        return jdbc.update("delete from gm_farm where member_id=?", memberId);
    }

    public int revokeSessions(UUID memberId) {
        return jdbc.update("delete from mb_member_session where member_id=?", memberId);
    }

    public int deleteSocialIdentities(UUID memberId) {
        return jdbc.update("delete from mb_member_social where member_id=?", memberId);
    }

    public int deleteMember(UUID memberId) {
        return jdbc.update("delete from mb_member where member_id=?", memberId);
    }

    public int deleteAgreements(UUID memberId) {
        return jdbc.update("delete from mb_member_agreement where member_id=?", memberId);
    }

    public int deleteCouponRedemptions(UUID memberId) {
        return jdbc.update("delete from mb_coupon_redemption where member_id=?", memberId);
    }
}

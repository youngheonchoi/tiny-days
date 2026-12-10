package com.tinydays.backend.mapper.coupon;

import java.sql.*;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Repository
public class CouponMapper {
    private final JdbcTemplate jdbc;
    public CouponMapper(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record Coupon(UUID id, String code, String name, long points, boolean active, Instant startsAt,
                         Instant expiresAt, Long maxUses, long usedCount, long version) {}
    public record Reward(UUID itemId, String name, String type, long quantity, boolean active) {
        public String typeName() { return switch(type) { case "STRUCTURE" -> "장식"; case "MAP_TILE" -> "바닥"; default -> "장난감"; }; }
    }
    public record Redemption(String nickname, String farmName, Instant usedAt) {}
    private static Instant instant(ResultSet r, String column) throws SQLException {
        var value = r.getTimestamp(column); return value == null ? null : value.toInstant();
    }
    private Coupon row(ResultSet r, int n) throws SQLException {
        return new Coupon(r.getObject("coupon_id",UUID.class),r.getString("code"),r.getString("name"),r.getLong("points"),r.getBoolean("active"),
                instant(r,"starts_dtm"),instant(r,"expires_dtm"),(Long)r.getObject("max_uses"),r.getLong("used_count"),r.getLong("version"));
    }
    public List<Coupon> list(int page) {
        return jdbc.query("select * from gm_coupon order by reg_dtm desc,coupon_id limit 20 offset ?",this::row,(long)page*20);
    }
    public long count() { return jdbc.queryForObject("select count(*) from gm_coupon",Long.class); }
    public Coupon get(UUID id) {
        return jdbc.query("select * from gm_coupon where coupon_id=?",this::row,id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"쿠폰을 찾을 수 없어요."));
    }
    public Optional<Coupon> lockCode(String code) {
        return jdbc.query("select * from gm_coupon where code=? for update",this::row,code).stream().findFirst();
    }
    public boolean existsCode(String code) { return jdbc.queryForObject("select count(*) from gm_coupon where code=?",Long.class,code)>0; }
    public void create(UUID id, String code, String name, long points, Instant start, Instant end, Long maxUses) {
        jdbc.update("insert into gm_coupon(coupon_id,code,name,points,starts_dtm,expires_dtm,max_uses) values(?,?,?,?,?,?,?)",
                id,code,name,points,start==null?null:Timestamp.from(start),end==null?null:Timestamp.from(end),maxUses);
    }
    public void addReward(UUID coupon, UUID item, String type, long quantity) {
        jdbc.update("insert into gm_coupon_reward(coupon_id,item_id,asset_type,quantity) values(?,?,?,?)",coupon,item,type,quantity);
    }
    public List<Reward> rewards(UUID id) {
        return jdbc.query("select r.item_id,i.name,r.asset_type,r.quantity,i.active from gm_coupon_reward r join gm_item i on i.item_id=r.item_id where r.coupon_id=? order by r.asset_type,i.code,r.item_id",
                (r,n) -> new Reward(r.getObject("item_id",UUID.class),r.getString("name"),r.getString("asset_type"),r.getLong("quantity"),r.getBoolean("active")),id);
    }
    public boolean redeemed(UUID member, UUID coupon) {
        return jdbc.queryForObject("select count(*) from mb_coupon_redemption where member_id=? and coupon_id=?",Long.class,member,coupon)>0;
    }
    public void redeem(UUID member, UUID coupon) {
        jdbc.update("insert into mb_coupon_redemption(member_id,coupon_id) values(?,?)",member,coupon);
        jdbc.update("update gm_coupon set used_count=used_count+1 where coupon_id=?",coupon);
    }
    public boolean setActive(UUID id, long version, boolean active) {
        return jdbc.update("update gm_coupon set active=?,version=version+1,mod_dtm=CURRENT_TIMESTAMP where coupon_id=? and version=?",active,id,version)==1;
    }
    public List<Redemption> recent(UUID coupon) {
        return jdbc.query("select m.nickname,f.name farm_name,r.reg_dtm from mb_coupon_redemption r join mb_member m on m.member_id=r.member_id left join gm_farm f on f.member_id=r.member_id where r.coupon_id=? order by r.reg_dtm desc,r.member_id limit 50",
                (r,n) -> new Redemption(r.getString("nickname"),r.getString("farm_name"),instant(r,"reg_dtm")),coupon);
    }
    public boolean usesItem(UUID item) { return jdbc.queryForObject("select count(*) from gm_coupon_reward where item_id=?",Long.class,item)>0; }
}

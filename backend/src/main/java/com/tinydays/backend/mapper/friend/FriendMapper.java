package com.tinydays.backend.mapper.friend;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;

@Repository
public class FriendMapper {
    private final JdbcTemplate jdbc;
    public FriendMapper(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public record Relation(UUID otherId, UUID requesterId, boolean accepted) {}
    public record Gift(UUID id, UUID recipientId, UUID senderId, UUID itemId, double position, Instant collectedAt) {}
    public record News(UUID id, UUID actorId, String nickname, String kind, String animalName, int amount,
                       UUID giftId, boolean pendingGift, Instant createdAt, boolean unread) {}
    public String code(UUID member) {
        var codes = jdbc.queryForList("select code from mb_friend_code where member_id=?", String.class, member);
        if (!codes.isEmpty()) return codes.getFirst();
        String code = UUID.randomUUID().toString().replace("-", "").substring(0,16).toUpperCase(Locale.ROOT);
        jdbc.update("insert into mb_friend_code(member_id,code) values(?,?)", member, code);
        return code;
    }
    public Optional<UUID> byCode(String code) {
        return jdbc.queryForList("select member_id from mb_friend_code where code=?", UUID.class, code).stream().findFirst();
    }
    public List<Relation> relations(UUID member) {
        return jdbc.query("select member_a,member_b,requester_id,accepted from mb_friend_pair where member_a=? or member_b=?",
            (r,n) -> new Relation(member.equals(r.getObject(1,UUID.class)) ? r.getObject(2,UUID.class) : r.getObject(1,UUID.class), r.getObject(3,UUID.class), r.getBoolean(4)), member,member);
    }
    public int count(UUID member) { return (int) relations(member).stream().filter(Relation::accepted).count(); }
    public Optional<Relation> relation(UUID a, UUID b) { return relations(a).stream().filter(r -> r.otherId().equals(b)).findFirst(); }
    public void request(UUID a, UUID b) {
        UUID first = a.toString().compareTo(b.toString()) < 0 ? a : b;
        jdbc.update("insert into mb_friend_pair(member_a,member_b,requester_id) values(?,?,?)", first,first.equals(a)?b:a,a);
    }
    public void accept(UUID a, UUID b) { jdbc.update("update mb_friend_pair set accepted=true where (member_a=? and member_b=?) or (member_a=? and member_b=?)",a,b,b,a); }
    public void remove(UUID a, UUID b) { jdbc.update("delete from mb_friend_pair where (member_a=? and member_b=?) or (member_a=? and member_b=?)",a,b,b,a); }
    public boolean done(UUID actor, UUID target, LocalDate day, String kind) {
        return jdbc.queryForObject("select count(*) from mb_friend_daily where actor_id=? and target_id=? and action_day=? and kind=?", Integer.class,actor,target,day,kind)>0;
    }
    public void record(UUID actor, UUID target, LocalDate day, String kind) {
        jdbc.update("insert into mb_friend_daily(actor_id,target_id,action_day,kind) values(?,?,?,?)",actor,target,day,kind);
    }
    public int giftLoad(UUID recipient, Instant now) {
        var start = now.truncatedTo(java.time.temporal.ChronoUnit.DAYS);
        return jdbc.queryForObject("select count(*) from gm_friend_gift where recipient_id=? and (collected_dtm is null or collected_dtm>=?)", Integer.class,recipient,Timestamp.from(start));
    }
    public List<Gift> gifts(UUID recipient) {
        return jdbc.query("select * from gm_friend_gift where recipient_id=? and collected_dtm is null order by reg_dtm,friend_gift_id", (r,n) -> gift(r),recipient);
    }
    private Gift gift(java.sql.ResultSet r) throws java.sql.SQLException {
        return new Gift(r.getObject("friend_gift_id",UUID.class),r.getObject("recipient_id",UUID.class),r.getObject("sender_id",UUID.class),r.getObject("item_id",UUID.class),r.getDouble("position"), r.getTimestamp("collected_dtm")==null?null:r.getTimestamp("collected_dtm").toInstant());
    }
    public Optional<Gift> gift(UUID id) { return jdbc.query("select * from gm_friend_gift where friend_gift_id=?",(r,n)->gift(r),id).stream().findFirst(); }
    public void send(UUID id, UUID sender, UUID recipient, UUID item, double position, Instant now) {
        jdbc.update("insert into gm_friend_gift(friend_gift_id,recipient_id,sender_id,item_id,position,reg_dtm) values(?,?,?,?,?,?)",id,recipient,sender,item,position,Timestamp.from(now));
    }
    public void collect(UUID id, Instant now) { jdbc.update("update gm_friend_gift set collected_dtm=? where friend_gift_id=? and collected_dtm is null",Timestamp.from(now),id); }
    public void news(UUID recipient, UUID actor, String kind, String animalName, int amount, UUID gift, Instant now) {
        jdbc.update("insert into mb_friend_news(friend_news_id,recipient_id,actor_id,kind,animal_name,amount,gift_id,reg_dtm) values(?,?,?,?,?,?,?,?)",UUID.randomUUID(),recipient,actor,kind,animalName,amount,gift,Timestamp.from(now));
    }
    public List<News> news(UUID recipient, Instant now) {
        return jdbc.query("select n.*,m.nickname,g.collected_dtm from mb_friend_news n left join mb_member m on m.member_id=n.actor_id left join gm_friend_gift g on g.friend_gift_id=n.gift_id where n.recipient_id=? and n.reg_dtm>? order by n.reg_dtm desc,n.friend_news_id",
            (r,n)->new News(r.getObject("friend_news_id",UUID.class),r.getObject("actor_id",UUID.class),r.getString("nickname")==null?"탈퇴한 사용자":r.getString("nickname"),r.getString("kind"),r.getString("animal_name"),r.getInt("amount"),r.getObject("gift_id",UUID.class),r.getObject("gift_id")!=null&&r.getTimestamp("collected_dtm")==null,r.getTimestamp("reg_dtm").toInstant(),r.getTimestamp("read_dtm")==null),recipient,Timestamp.from(now.minusSeconds(30*86400L)));
    }
    public boolean unread(UUID recipient, Instant now) {
        return jdbc.queryForObject("select count(*) from mb_friend_news where recipient_id=? and read_dtm is null and reg_dtm>?",Integer.class,recipient,Timestamp.from(now.minusSeconds(30*86400L)))>0;
    }
    public void read(UUID member, Instant through, Instant now) {
        jdbc.update("update mb_friend_news set read_dtm=? where recipient_id=? and read_dtm is null and reg_dtm<=?",Timestamp.from(now),member,Timestamp.from(through.isAfter(now)?now:through));
    }
    public void cleanup(Instant now) {
        jdbc.update("delete from mb_friend_news where reg_dtm<=?", Timestamp.from(now.minusSeconds(30*86400L)));
        jdbc.update("delete from mb_friend_daily where action_day<?",LocalDate.ofInstant(now,ZoneOffset.UTC).minusDays(30));
    }
}

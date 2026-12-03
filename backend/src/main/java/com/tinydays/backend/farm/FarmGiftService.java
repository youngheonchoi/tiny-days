package com.tinydays.backend.farm;

import com.tinydays.backend.member.MemberRepository;
import java.time.*;
import java.util.UUID;
import java.security.SecureRandom;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class FarmGiftService {
    private static final int DAILY_LIMIT=5;
    private final MemberRepository members;
    private final FarmRepository farms;
    private final JdbcTemplate jdbc;
    private final SecureRandom random=new SecureRandom();
    public FarmGiftService(MemberRepository members,FarmRepository farms,JdbcTemplate jdbc) { this.members=members; this.farms=farms; this.jdbc=jdbc; }
    public record State(UUID giftId,Double position,int reward,int remaining,String points,boolean collected,Instant expiresAt,Instant serverTime) {}
    private record Row(LocalDate cycle,int count,int seconds,Instant lastVisit,UUID pending,Double position,UUID lastCollected,Instant expiresAt) {}
    private Farm lock(UUID member) {
        members.lockById(member).filter(m->m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return farms.findByMemberId(member).orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"농장을 먼저 만들어주세요."));
    }
    private LocalDate cycle(Instant now) { return now.atOffset(ZoneOffset.UTC).toLocalDate(); }
    private Row load(Farm farm,Instant now) {
        var rows=jdbc.query("select * from gm_farm_gift where farm_id=?",(r,n)->new Row(r.getObject("cycle_date",LocalDate.class),r.getInt("collected_count"),r.getInt("active_seconds"),r.getTimestamp("last_visit_dtm").toInstant(),r.getObject("pending_gift_id",UUID.class),(Double)r.getObject("gift_position"),r.getObject("last_collected_id",UUID.class),r.getTimestamp("pending_expires_dtm")==null?null:r.getTimestamp("pending_expires_dtm").toInstant()),farm.getId());
        return rows.isEmpty()?new Row(cycle(now),0,0,now,null,null,null,null):rows.getFirst();
    }
    private void save(Farm farm,Row row) {
        int changed=jdbc.update("update gm_farm_gift set cycle_date=?,collected_count=?,active_seconds=?,last_visit_dtm=?,pending_gift_id=?,gift_position=?,last_collected_id=?,pending_expires_dtm=? where farm_id=?",row.cycle(),row.count(),row.seconds(),row.lastVisit(),row.pending(),row.position(),row.lastCollected(),row.expiresAt(),farm.getId());
        if(changed==0) jdbc.update("insert into gm_farm_gift(farm_id,cycle_date,collected_count,active_seconds,last_visit_dtm,pending_gift_id,gift_position,last_collected_id,pending_expires_dtm) values(?,?,?,?,?,?,?,?,?)",farm.getId(),row.cycle(),row.count(),row.seconds(),row.lastVisit(),row.pending(),row.position(),row.lastCollected(),row.expiresAt());
    }
    private State state(Farm farm,Row row,boolean collected) {
        var now=Instant.now(); boolean visible=row.pending()!=null&&row.expiresAt().isAfter(now);
        int count=row.cycle().equals(cycle(now))?row.count():0;
        return new State(visible?row.pending():null,visible?row.position():null,50,Math.max(0,DAILY_LIMIT-count),Long.toString(farm.getPoints()),collected,visible?row.expiresAt():null,now);
    }
    public State visit(UUID member) {
        var farm=lock(member); var now=Instant.now(); var row=load(farm,now); var today=cycle(now);
        boolean newDay=!row.cycle().equals(today);
        int count=newDay?0:row.count(), seconds=row.seconds();
        long gap=Duration.between(row.lastVisit(),now).getSeconds();
        Instant visitedAt=now;
        // No offline catch-up. Multiple windows share one server clock and one member lock.
        if(!newDay&&count<DAILY_LIMIT&&gap>=0&&gap<=90) {
            seconds=Math.min(1800,seconds+(int)Math.min(gap,30));
            // Carry fractions of a second across visits instead of losing them on every poll.
            if(gap<=30) visitedAt=row.lastVisit().plusSeconds(gap);
        }
        UUID pending=row.pending(); Double position=row.position();
        Instant expiresAt=row.expiresAt();
        if(pending!=null&&!expiresAt.isAfter(now)) { pending=null; position=null; expiresAt=null; }
        if(pending==null&&count<DAILY_LIMIT&&seconds>=1800) { pending=UUID.randomUUID(); position=0.15+random.nextDouble()*0.7; seconds=0; expiresAt=now.plusSeconds(300); }
        var next=new Row(today,count,seconds,visitedAt,pending,position,row.lastCollected(),expiresAt); save(farm,next); return state(farm,next,false);
    }
    public State collect(UUID member,UUID id) {
        var farm=lock(member); var now=Instant.now(); var row=load(farm,now);
        if(id.equals(row.lastCollected())) return state(farm,row,false);
        int count=row.cycle().equals(cycle(now))?row.count():0;
        if(!id.equals(row.pending())||row.expiresAt()==null||!row.expiresAt().isAfter(now)||count>=DAILY_LIMIT) throw new ResponseStatusException(HttpStatus.CONFLICT,"이미 주웠거나 사라진 선물이에요.");
        farm.earnPoints(50); farms.flush();
        // Keep the next appearance anchored to the previous spawn, not to pickup time.
        var next=new Row(cycle(now),count+1,row.seconds(),row.lastVisit(),null,null,id,null); save(farm,next); return state(farm,next,true);
    }
}

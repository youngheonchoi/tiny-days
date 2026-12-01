package com.tinydays.backend.animal;

import com.tinydays.backend.member.MemberRepository;
import com.tinydays.backend.farm.FarmRepository;
import java.util.*;
import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ShelterIntakeService {
    private final JdbcTemplate jdbc;
    private final MemberRepository members;
    private final FarmRepository farms;
    private final FarmAnimalRepository owned;
    public ShelterIntakeService(JdbcTemplate jdbc,MemberRepository members,FarmRepository farms,FarmAnimalRepository owned) {
        this.jdbc=jdbc; this.members=members; this.farms=farms; this.owned=owned;
    }
    public record Entry(UUID intakeId,UUID id,String name,String description,boolean active,boolean hasImage,String reason,boolean published,long version) {}
    private String reason(String reason) {
        String value=reason==null?"":reason.strip();
        if(value.isBlank()||value.length()>500) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"사유는 1~500자로 입력해주세요.");
        return value;
    }
    public void release(UUID member,UUID id,String reason) {
        String value=reason(reason);
        members.lockById(member).filter(m->m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var farm=farms.findByMemberId(member).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        var animal=owned.findById(id).filter(a->a.getFarmId().equals(farm.getId()))
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(animal.isSheltered()) return;
        animal.shelter();
        jdbc.update("insert into gm_shelter_intake(intake_id,farm_animal_id,reason) values(?,?,?)",UUID.randomUUID(),id,value);
    }
    public List<Entry> list(boolean admin,int page) {
        var date=AnimalShelterService.visitDate(Instant.now());
        if(!admin) selectDaily(date);
        return jdbc.query("""
            select s.intake_id,a.animal_id,coalesce(f.custom_name,a.name) as name,a.description,a.active,
                exists(select 1 from gm_animal_asset asset where asset.animal_id=a.animal_id) as has_image,
                s.reason,s.published,s.version
            from gm_shelter_intake s join gm_farm_animal f on f.farm_animal_id=s.farm_animal_id
            join gm_animal a on a.animal_id=f.animal_id
            where (? or (s.published=true and exists (
                select 1 from gm_shelter_daily_intake d where d.visit_date=? and d.intake_id=s.intake_id
            ))) order by s.reg_dtm desc,s.intake_id limit 20 offset ?
            """,(row,index)->new Entry(row.getObject("intake_id",UUID.class),row.getObject("animal_id",UUID.class),
                row.getString("name"),row.getString("description"),row.getBoolean("active"),row.getBoolean("has_image"),
                row.getString("reason"),row.getBoolean("published"),row.getLong("version")),admin,date,admin?Math.clamp(page,0,100000)*20:0);
    }
    private void selectDaily(LocalDate date) {
        jdbc.queryForObject("select id from gm_shelter_visit_lock where id=1 for update",Integer.class);
        if(jdbc.queryForObject("select count(*) from gm_shelter_intake_day where visit_date=?",Integer.class,date)>0) return;
        var candidates=new ArrayList<>(jdbc.query("select intake_id from gm_shelter_intake where published=true and reg_dtm<=?",
            (row,index)->row.getObject(1,UUID.class),java.sql.Timestamp.from(date.atStartOfDay(ZoneOffset.UTC).toInstant())));
        Collections.shuffle(candidates,new java.security.SecureRandom());
        jdbc.update("insert into gm_shelter_intake_day(visit_date) values(?)",date);
        for(UUID id:candidates.stream().limit(3).toList())
            jdbc.update("insert into gm_shelter_daily_intake(visit_date,intake_id) values(?,?)",date,id);
    }
    public void moderate(UUID id,String reason,boolean published,long version) {
        int changed=jdbc.update("update gm_shelter_intake set reason=?,published=?,version=version+1 where intake_id=? and version=?",
            reason(reason),published,id,version);
        if(changed==0) throw new ResponseStatusException(HttpStatus.CONFLICT,"다른 창에서 변경되었어요. 다시 불러와주세요.");
    }
}

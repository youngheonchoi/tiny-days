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
    private final AnimalCollectionService collection;
    public ShelterIntakeService(JdbcTemplate jdbc,MemberRepository members,FarmRepository farms,FarmAnimalRepository owned,AnimalCollectionService collection) {
        this.jdbc=jdbc; this.members=members; this.farms=farms; this.owned=owned; this.collection=collection;
    }
    public record Entry(UUID intakeId,UUID id,String name,String description,boolean active,boolean hasImage,String reason,boolean published,long version,boolean adopted) {}
    private String reason(String reason) {
        String value=reason==null?"":reason.strip();
        if(value.isBlank()||value.length()>50) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"사유는 1~50자로 입력해주세요.");
        return value;
    }
    public void release(UUID member,UUID id,String reason) {
        String value=reason(reason);
        members.lockById(member).filter(m->m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var farm=farms.findByMemberId(member).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        var animal=owned.findById(id).filter(a->farm.getId().equals(a.getFarmId()))
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(animal.isSheltered()) return;
        animal.shelter();
        jdbc.update("insert into gm_shelter_intake(intake_id,farm_animal_id,reason,published) values(?,?,?,false)",UUID.randomUUID(),id,value);
    }
    public List<Entry> adminList(int page) { return queryList(null,true,page,AnimalShelterService.visitDate(Instant.now())); }
    public List<Entry> list(UUID memberId,int page) {
        members.lockById(memberId).filter(m->m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var date=AnimalShelterService.visitDate(Instant.now());
        selectDaily(memberId,date);
        return queryList(memberId,false,page,date);
    }
    private List<Entry> queryList(UUID memberId,boolean admin,int page,LocalDate date) {
        return jdbc.query("""
            select s.intake_id,a.animal_id,coalesce(f.custom_name,a.name) as name,a.description,a.active,
                exists(select 1 from gm_animal_asset asset where asset.animal_id=a.animal_id) as has_image,
                s.reason,s.published,s.version,s.adopted_dtm,coalesce((select d.display_order from gm_shelter_daily_intake d where d.member_id=? and d.visit_date=? and d.intake_id=s.intake_id),0) as display_order
            from gm_shelter_intake s join gm_farm_animal f on f.farm_animal_id=s.farm_animal_id
            join gm_animal a on a.animal_id=f.animal_id
            where (? or (s.published=true and a.active=true and exists (
                select 1 from gm_shelter_daily_intake d where d.member_id=? and d.visit_date=? and d.intake_id=s.intake_id
            ))) order by display_order,s.reg_dtm desc,s.intake_id limit 20 offset ?
            """,(row,index)->new Entry(row.getObject("intake_id",UUID.class),row.getObject("animal_id",UUID.class),
                row.getString("name"),row.getString("description"),row.getBoolean("active"),row.getBoolean("has_image"),
                row.getString("reason"),row.getBoolean("published"),row.getLong("version"),row.getTimestamp("adopted_dtm")!=null),memberId,date,admin,memberId,date,admin?Math.clamp(page,0,100000)*20:0);
    }
    // Callers hold the member lock shared with farm mutations and withdrawal.
    private void selectDaily(UUID memberId,LocalDate date) {
        if(jdbc.queryForObject("select count(*) from gm_shelter_intake_day where member_id=? and visit_date=?",Integer.class,memberId,date)>0) return;
        var candidates=new ArrayList<>(jdbc.query("select s.intake_id from gm_shelter_intake s join gm_farm_animal f on f.farm_animal_id=s.farm_animal_id join gm_animal a on a.animal_id=f.animal_id where s.published=true and s.adopted_dtm is null and f.sheltered=true and a.active=true and s.reg_dtm<=?",
            (row,index)->row.getObject(1,UUID.class),java.sql.Timestamp.from(date.atStartOfDay(ZoneOffset.UTC).toInstant())));
        Collections.shuffle(candidates,new java.security.SecureRandom());
        jdbc.update("insert into gm_shelter_intake_day(member_id,visit_date) values(?,?)",memberId,date);
        int order=0;
        for(UUID id:candidates.stream().limit(3).toList())
            jdbc.update("insert into gm_shelter_daily_intake(member_id,visit_date,intake_id,display_order) values(?,?,?,?)",memberId,date,id,order++);
    }
    public record ClientState(List<Entry> entries,boolean canAdopt,LocalDate visitDate) {}
    public ClientState state(UUID memberId) {
        members.lockById(memberId).filter(m->m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var farm=farms.findByMemberId(memberId); var date=AnimalShelterService.visitDate(Instant.now());
        boolean available=farm.isPresent()&&jdbc.queryForObject("select count(*) from gm_shelter_intake_adoption where farm_id=? and visit_date=?",Integer.class,farm.get().getId(),date)==0;
        selectDaily(memberId,date);
        return new ClientState(queryList(memberId,false,0,date),available,date);
    }
    public ClientState adopt(UUID memberId,UUID intakeId) {
        members.lockById(memberId).filter(m->m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var farm=farms.findByMemberId(memberId).orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"농장을 먼저 만들어주세요."));
        var date=AnimalShelterService.visitDate(Instant.now());
        var previous=jdbc.queryForList("select intake_id from gm_shelter_intake_adoption where farm_id=? and visit_date=?",farm.getId(),date);
        if(!previous.isEmpty()) {
            if(intakeId.equals(previous.getFirst().get("intake_id"))) return state(memberId);
            throw new ResponseStatusException(HttpStatus.CONFLICT,"새 가족을 기다리는 동물은 하루 한 마리만 데려갈 수 있어요.");
        }
        selectDaily(memberId,date);
        var records=jdbc.queryForList("select farm_animal_id,published,adopted_dtm from gm_shelter_intake where intake_id=? for update",intakeId);
        if(records.isEmpty()||!Boolean.TRUE.equals(records.getFirst().get("published"))||records.getFirst().get("adopted_dtm")!=null
            ||jdbc.queryForObject("select count(*) from gm_shelter_daily_intake where member_id=? and visit_date=? and intake_id=?",Integer.class,memberId,date,intakeId)==0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"지금은 데려갈 수 없는 동물이에요. 목록을 다시 확인해주세요.");
        var source=owned.findById((UUID)records.getFirst().get("farm_animal_id")).orElseThrow();
        if(!source.isSheltered()||!jdbc.queryForObject("select active from gm_animal where animal_id=?",Boolean.class,source.getAnimalId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"지금은 데려갈 수 없는 동물이에요.");
        if(owned.findByFarmId(farm.getId()).size()>=farm.getGrade().getAnimalCapacity())
            throw new ResponseStatusException(HttpStatus.CONFLICT,"동물 보유 한도에 도달했어요.");
        var adopted=new FarmAnimal(farm.getId(),source.getAnimalId());
        if(source.getCustomName()!=null) adopted.setCustomName(source.getCustomName());
        owned.saveAndFlush(adopted);
        jdbc.update("update gm_shelter_intake set adopted_dtm=CURRENT_TIMESTAMP,adopted_animal_id=?,version=version+1 where intake_id=?",adopted.getId(),intakeId);
        jdbc.update("insert into gm_shelter_intake_adoption(farm_id,visit_date,intake_id) values(?,?,?)",farm.getId(),date,intakeId);
        collection.register(farm.getId(),source.getAnimalId());
        return state(memberId);
    }
    public void moderate(UUID id,String reason,boolean published,long version) {
        int changed=jdbc.update("update gm_shelter_intake set reason=?,published=?,version=version+1 where intake_id=? and version=?",
            reason(reason),published,id,version);
        if(changed==0) throw new ResponseStatusException(HttpStatus.CONFLICT,"다른 창에서 변경되었어요. 다시 불러와주세요.");
    }
}

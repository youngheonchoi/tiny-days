package com.tinydays.backend.auth;

import com.tinydays.backend.animal.*;
import com.tinydays.backend.farm.*;
import com.tinydays.backend.member.MemberRepository;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
public class AccountOverviewController {
    private final JdbcTemplate jdbc;
    private final MemberRepository members;
    private final FarmRepository farms;
    private final ClientAccountService accounts;
    private final AnimalCareService care;
    public AccountOverviewController(JdbcTemplate jdbc, MemberRepository members, FarmRepository farms, ClientAccountService accounts, AnimalCareService care) {
        this.jdbc=jdbc; this.members=members; this.farms=farms; this.accounts=accounts; this.care=care;
    }
    public record Metric(String label,String value,String unit) {}
    public record Section(String title,List<Metric> metrics) {}
    public record Species(String name,long count) {}
    public record Activity(String title,String detail,Instant at) {}
    public record Overview(Map<String,Object> profile,String email,Instant joinedAt,Instant lastLoginAt,Instant farmCreatedAt,
        String nextGrade,String nextGradeExperience,String remainingExperience,String experiencePoints,double gradeProgress,List<Section> sections,List<Species> species,List<Activity> activities) {}
    private Metric count(String label,String sql,Object... args) { return new Metric(label,Long.toString(jdbc.queryForObject(sql,Long.class,args)),label.contains("날짜")?"일":label.endsWith("동물")?"마리":label.endsWith("기록")?"회":label.endsWith("종류")?"종":"개"); }
    private Metric number(String label,long n,String unit) { return new Metric(label,Long.toString(n),unit); }
    private Metric avg(String label,List<AnimalCareService.State> animals,java.util.function.ToIntFunction<AnimalCareService.State> value) {
        return new Metric(label,animals.isEmpty()?"—":String.format(Locale.ROOT,"%.1f",animals.stream().mapToInt(value).average().orElse(0)),"%");
    }
    @GetMapping("/api/client/me/overview")
    @Transactional
    public Overview overview(Authentication authentication) {
        UUID memberId=(UUID)authentication.getPrincipal();
        var member=members.lockById(memberId).filter(m->m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var selected=farms.findByMemberId(memberId);
        if(selected.isEmpty()) return new Overview(accounts.profile(memberId),member.getEmail(),member.getCreatedAt(),member.getLastLoginAt(),null,null,null,null,"0",0,List.of(),List.of(),List.of());
        var farm=selected.get(); var id=farm.getId(); var animals=care.list(memberId);
        var grade=farm.getGrade(); var grades=FarmGrade.values(); var next=grade.ordinal()+1<grades.length?grades[grade.ordinal()+1]:null;
        double progress=next==null?100:Math.max(0,Math.min(100,100.0*(farm.getExperiencePoints()-grade.getRequiredExperience())/(next.getRequiredExperience()-grade.getRequiredExperience())));
        var sections=new ArrayList<Section>();
        sections.add(new Section("농장의 발자취",List.of(
            number("함께한 날짜",java.time.temporal.ChronoUnit.DAYS.between(member.getCreatedAt().atZone(ZoneId.of("Asia/Seoul")).toLocalDate(),LocalDate.now(ZoneId.of("Asia/Seoul")))+1,"일"),
            number("보유 포인트",farm.getPoints(),"P"),number("누적 획득 포인트",farm.getTotalEarnedPoints(),"P"),number("사용한 포인트",farm.getTotalEarnedPoints()-farm.getPoints(),"P"),
            number("보유 동물",animals.size(),"마리"),number("최대 보유 수",grade.getAnimalCapacity(),"마리"),number("남은 자리",Math.max(0,grade.getAnimalCapacity()-animals.size()),"마리"))));
        sections.add(new Section("동물 돌봄 현황",List.of(
            number("배고픈 동물",animals.stream().filter(a->a.fullness()<100).count(),"마리"),number("아픈 동물",animals.stream().filter(a->a.health()<100).count(),"마리"),
            number("쓰다듬기 요청",animals.stream().filter(a->"PET".equals(a.bubble())).count(),"마리"),number("성장 가능한 동물",animals.stream().filter(AnimalCareService.State::canGrow).count(),"마리"),
            number("친밀도 가득",animals.stream().filter(a->a.intimacy()==100).count(),"마리"),number("장난감 장착 동물",animals.stream().filter(a->a.toyItemId()!=null).count(),"마리"),
            number("이름 지은 동물",animals.stream().filter(a->!a.canName()).count(),"마리"),avg("평균 포만감",animals,AnimalCareService.State::fullness),avg("평균 건강",animals,AnimalCareService.State::health),avg("평균 친밀도",animals,AnimalCareService.State::intimacy))));
        long discovered=jdbc.queryForObject("select count(*) from gm_animal_collection where farm_id=?",Long.class,id);
        long total=jdbc.queryForObject("select count(*) from gm_animal a where a.active=true or exists(select 1 from gm_animal_collection c where c.animal_id=a.animal_id and c.farm_id=?)",Long.class,id);
        sections.add(new Section("만남과 성장",List.of(number("발견한 동물 종류",discovered,"종"),number("도감 전체 종류",total,"종"),new Metric("도감 달성률",total==0?"0":String.format(Locale.ROOT,"%.1f",100.0*discovered/total),"%"),
            count("입양 기록","select count(*) from gm_shelter_adoption where farm_id=?",id),count("입양한 날짜","select count(distinct visit_date) from gm_shelter_adoption where farm_id=?",id),
            count("성장 기록","select count(*) from gm_animal_evolution e join gm_farm_animal a on a.farm_animal_id=e.farm_animal_id where a.farm_id=?",id),
            count("성장한 보유 동물","select count(*) from gm_farm_animal f join gm_animal a on a.animal_id=f.animal_id where f.farm_id=? and f.sheltered=false and a.parent_animal_id is not null",id),
            count("보호소로 보낸 동물","select count(*) from gm_shelter_intake s join gm_farm_animal a on a.farm_animal_id=s.farm_animal_id where a.farm_id=?",id))));
        var inventory=new ArrayList<Metric>();
        inventory.add(count("아이템 종류","select count(*) from gm_inventory where farm_id=?",id));
        inventory.add(count("아이템 총 수량","select coalesce(sum(quantity),0) from gm_inventory where farm_id=?",id));
        for(var type:List.of("STRUCTURE","MAP_TILE","TOY")) {
            String label=switch(type){case "STRUCTURE"->"장식";case "MAP_TILE"->"바닥";default->"장난감";};
            inventory.add(count(label+" 종류","select count(*) from gm_inventory where farm_id=? and asset_type=?",id,type));
            inventory.add(count(label+" 보유 수량","select coalesce(sum(quantity),0) from gm_inventory where farm_id=? and asset_type=?",id,type));
        }
        inventory.add(count("배치한 장식","select count(*) from gm_decoration_placement where farm_id=?",id));
        inventory.add(count("구매 기록","select count(*) from gm_item_purchase where farm_id=?",id));
        for(String toyGrade:List.of("일반","특별","희귀","명품")) inventory.add(count(toyGrade+" 장난감","select coalesce(sum(i.quantity),0) from gm_inventory i join gm_toy_item t on t.item_id=i.item_id where i.farm_id=? and t.grade=?",id,toyGrade));
        sections.add(new Section("가방과 꾸미기",inventory));
        var species=jdbc.query("select a.name,count(*) as n from gm_farm_animal f join gm_animal a on a.animal_id=f.animal_id where f.farm_id=? and f.sheltered=false group by a.name order by n desc,a.name",(r,n)->new Species(r.getString("name"),r.getLong("n")),id);
        var activities=new ArrayList<Activity>();
        activities.addAll(jdbc.query("select a.name,p.reg_dtm from gm_item_purchase p join gm_item a on a.item_id=p.item_id where p.farm_id=? order by p.reg_dtm desc limit 10",(r,n)->new Activity("아이템 구매",r.getString("name"),r.getTimestamp("reg_dtm").toInstant()),id));
        activities.addAll(jdbc.query("select a.name,p.reg_dtm from gm_shelter_adoption p join gm_animal a on a.animal_id=p.animal_id where p.farm_id=? order by p.reg_dtm desc limit 10",(r,n)->new Activity("동물 입양",r.getString("name"),r.getTimestamp("reg_dtm").toInstant()),id));
        activities.addAll(jdbc.query("select a.name,e.reg_dtm from gm_animal_evolution e join gm_farm_animal f on f.farm_animal_id=e.farm_animal_id join gm_animal a on a.animal_id=e.to_animal_id where f.farm_id=? order by e.reg_dtm desc limit 10",(r,n)->new Activity("동물 성장",r.getString("name"),r.getTimestamp("reg_dtm").toInstant()),id));
        activities.addAll(jdbc.query("select coalesce(f.custom_name,a.name) as name,s.reg_dtm from gm_shelter_intake s join gm_farm_animal f on f.farm_animal_id=s.farm_animal_id join gm_animal a on a.animal_id=f.animal_id where f.farm_id=? order by s.reg_dtm desc limit 10",(r,n)->new Activity("보호소로 보내기",r.getString("name"),r.getTimestamp("reg_dtm").toInstant()),id));
        var created=jdbc.queryForObject("select reg_dtm from gm_farm where farm_id=?",java.sql.Timestamp.class,id).toInstant();
        return new Overview(accounts.profile(memberId),member.getEmail(),member.getCreatedAt(),member.getLastLoginAt(),created,next==null?null:next.getDisplayName(),next==null?null:Long.toString(next.getRequiredExperience()),next==null?"0":Long.toString(Math.max(0,next.getRequiredExperience()-farm.getExperiencePoints())),Long.toString(farm.getExperiencePoints()),progress,sections,species,activities.stream().sorted(Comparator.comparing(Activity::at).reversed()).limit(12).toList());
    }
}

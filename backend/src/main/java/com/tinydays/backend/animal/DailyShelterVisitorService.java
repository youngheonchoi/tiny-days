package com.tinydays.backend.animal;

import com.tinydays.backend.member.MemberRepository;
import java.time.LocalDate;
import java.util.*;
import java.security.SecureRandom;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class DailyShelterVisitorService {
    private final JdbcTemplate jdbc;
    private final AnimalRepository animals;
    private final MemberRepository members;
    private final SecureRandom random=new SecureRandom();
    public DailyShelterVisitorService(JdbcTemplate jdbc,AnimalRepository animals,MemberRepository members) { this.jdbc=jdbc; this.animals=animals; this.members=members; }
    public List<Animal> visitors(UUID memberId,LocalDate date) {
        members.lockById(memberId).filter(m->m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var saved=new ArrayList<>(jdbc.query("select animal_id from gm_shelter_daily_visitor where member_id=? and visit_date=? order by animal_id",
            (row,index)->row.getObject(1,UUID.class),memberId,date));
        if(jdbc.queryForObject("select count(*) from gm_shelter_visitor_day where member_id=? and visit_date=?",Integer.class,memberId,date)==0) {
            jdbc.update("insert into gm_shelter_visitor_day(member_id,visit_date) values(?,?)",memberId,date);
            var candidates=new ArrayList<>(animals.findByActiveTrueOrderByNameAscCodeAsc().stream()
                .filter(a->a.getParentAnimalId()==null&&!saved.contains(a.getId())).toList());
            Collections.shuffle(candidates,random);
            for(var candidate:candidates.stream().limit(Math.max(0,3-saved.size())).toList()) {
                jdbc.update("insert into gm_shelter_daily_visitor(member_id,visit_date,animal_id) values(?,?,?)",memberId,date,candidate.getId());
                saved.add(candidate.getId());
            }
        }
        return animals.findAllById(saved).stream().filter(a->a.isActive()&&a.getParentAnimalId()==null)
            .sorted(Comparator.comparing(Animal::getName).thenComparing(Animal::getId)).toList();
    }
}

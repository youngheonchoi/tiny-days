package com.tinydays.backend.animal;

import java.time.LocalDate;
import java.util.*;
import java.security.SecureRandom;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class DailyShelterVisitorService {
    private final JdbcTemplate jdbc;
    private final AnimalRepository animals;
    private final SecureRandom random=new SecureRandom();
    public DailyShelterVisitorService(JdbcTemplate jdbc,AnimalRepository animals) { this.jdbc=jdbc; this.animals=animals; }
    public List<Animal> visitors(LocalDate date) {
        jdbc.queryForObject("select id from gm_shelter_visit_lock where id=1 for update",Integer.class);
        var saved=new ArrayList<>(jdbc.query("select animal_id from gm_shelter_daily_visitor where visit_date=? order by animal_id",
            (row,index)->row.getObject(1,UUID.class),date));
        if(jdbc.queryForObject("select count(*) from gm_shelter_visitor_day where visit_date=?",Integer.class,date)==0) {
            var candidates=new ArrayList<>(animals.findByActiveTrueOrderByNameAscCodeAsc().stream()
                .filter(a->a.getParentAnimalId()==null&&!saved.contains(a.getId())).toList());
            Collections.shuffle(candidates,random);
            for(var candidate:candidates.stream().limit(Math.max(0,3-saved.size())).toList()) {
                jdbc.update("insert into gm_shelter_daily_visitor(visit_date,animal_id) values(?,?)",date,candidate.getId());
                saved.add(candidate.getId());
            }
            if(!saved.isEmpty()) jdbc.update("insert into gm_shelter_visitor_day(visit_date) values(?)",date);
        }
        return animals.findAllById(saved).stream().filter(a->a.isActive()&&a.getParentAnimalId()==null)
            .sorted(Comparator.comparing(Animal::getName).thenComparing(Animal::getId)).toList();
    }
}

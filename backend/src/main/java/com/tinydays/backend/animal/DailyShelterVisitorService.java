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
    public Optional<Animal> visitor(LocalDate date) {
        jdbc.queryForObject("select id from gm_shelter_visit_lock where id=1 for update",Integer.class);
        var saved=jdbc.query("select animal_id from gm_shelter_daily_visitor where visit_date=?",
            (row,index)->row.getObject(1,UUID.class),date);
        if(!saved.isEmpty()) return animals.findById(saved.getFirst()).filter(a->a.isActive()&&a.getParentAnimalId()==null);
        var candidates=animals.findByActiveTrueOrderByNameAscCodeAsc().stream().filter(a->a.getParentAnimalId()==null).toList();
        if(candidates.isEmpty()) return Optional.empty();
        var selected=candidates.get(random.nextInt(candidates.size()));
        jdbc.update("insert into gm_shelter_daily_visitor(visit_date,animal_id) values(?,?)",date,selected.getId());
        return Optional.of(selected);
    }
}

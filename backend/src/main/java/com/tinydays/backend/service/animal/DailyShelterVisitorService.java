package com.tinydays.backend.service.animal;

import com.tinydays.backend.entity.animal.Animal;
import com.tinydays.backend.mapper.animal.AnimalRepository;
import com.tinydays.backend.mapper.animal.DailyShelterVisitorMapper;
import com.tinydays.backend.mapper.member.MemberRepository;

import java.time.LocalDate;
import java.util.*;
import java.security.SecureRandom;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class DailyShelterVisitorService {
    private final DailyShelterVisitorMapper mapper;
    private final AnimalRepository animals;
    private final MemberRepository members;
    private final SecureRandom random = new SecureRandom();

    public DailyShelterVisitorService(DailyShelterVisitorMapper mapper, AnimalRepository animals, MemberRepository members) {
        this.mapper = mapper;
        this.animals = animals;
        this.members = members;
    }

    public List<Animal> visitors(UUID memberId, LocalDate date) {
        members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var saved = new ArrayList<>(mapper.visitorIds(memberId, date));
        if (mapper.dayCount(memberId, date) == 0) {
            mapper.insertDay(memberId, date);
            var candidates = new ArrayList<>(animals.findByActiveTrueOrderByNameAscCodeAsc().stream()
                    .filter(a -> a.getParentAnimalId() == null && !saved.contains(a.getId())).toList());
            Collections.shuffle(candidates, random);
            for (var candidate : candidates.stream().limit(Math.max(0, 3 - saved.size())).toList()) {
                mapper.insertVisitor(memberId, date, candidate.getId());
                saved.add(candidate.getId());
            }
        }
        return animals.findAllById(saved).stream().filter(a -> a.isActive() && a.getParentAnimalId() == null)
                .sorted(Comparator.comparing(Animal::getName).thenComparing(Animal::getId)).toList();
    }
}

package com.tinydays.backend.animal;

import com.tinydays.backend.farm.FarmRepository;
import com.tinydays.backend.member.MemberRepository;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class AnimalCollectionService {
    private final JdbcTemplate jdbc;
    private final AnimalRepository animals;
    private final AnimalAssetRepository assets;
    private final FarmRepository farms;
    private final MemberRepository members;

    public AnimalCollectionService(JdbcTemplate jdbc,AnimalRepository animals,AnimalAssetRepository assets,
            FarmRepository farms,MemberRepository members) {
        this.jdbc=jdbc; this.animals=animals; this.assets=assets; this.farms=farms; this.members=members;
    }
    // Callers hold the member lock so repeated or concurrent acquisitions register once.
    public void register(UUID farmId,UUID animalId) {
        jdbc.update("insert into gm_animal_collection(farm_id,animal_id) select ?,? where not exists (select 1 from gm_animal_collection where farm_id=? and animal_id=?)",
            farmId,animalId,farmId,animalId);
    }
    public record Entry(UUID id,String name,String description,boolean active,boolean hasImage,boolean discovered) {}
    public record Group(UUID id,String name,List<Entry> animals) {}

    public List<Group> list(UUID memberId) {
        members.lockById(memberId).filter(m->m.isActive()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var discovered=new HashSet<UUID>();
        farms.findByMemberId(memberId).ifPresent(farm->discovered.addAll(jdbc.query(
            "select animal_id from gm_animal_collection where farm_id=?",(row,index)->row.getObject(1,UUID.class),farm.getId())));
        var registered=animals.findAll().stream().sorted(Comparator.comparing(Animal::getCode)).toList();
        var withImages=new HashSet<UUID>();
        assets.findAll().forEach(asset->withImages.add(asset.getAnimalId()));
        return registered.stream().filter(a->a.getParentAnimalId()==null)
            .sorted(Comparator.comparing(Animal::getName).thenComparing(Animal::getCode))
            .map(root->{
                var entries=new ArrayList<Entry>();
                entries.add(entry(root,withImages,discovered));
                registered.stream().filter(a->root.getId().equals(a.getParentAnimalId()))
                    .forEach(a->entries.add(entry(a,withImages,discovered)));
                return new Group(root.getId(),root.getName(),entries);
            }).toList();
    }
    private Entry entry(Animal animal,Set<UUID> withImages,Set<UUID> discovered) {
        return new Entry(animal.getId(),animal.getName(),animal.getDescription(),animal.isActive(),
            withImages.contains(animal.getId()),discovered.contains(animal.getId()));
    }
}

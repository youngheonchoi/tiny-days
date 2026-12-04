package com.tinydays.backend.service.animal;

import com.tinydays.backend.entity.animal.Animal;
import com.tinydays.backend.mapper.animal.AnimalAssetRepository;
import com.tinydays.backend.mapper.animal.AnimalCollectionMapper;
import com.tinydays.backend.mapper.animal.AnimalRepository;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;

import java.util.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class AnimalCollectionService {
    private final AnimalCollectionMapper mapper;
    private final AnimalRepository animals;
    private final AnimalAssetRepository assets;
    private final FarmRepository farms;
    private final MemberRepository members;

    public AnimalCollectionService(AnimalCollectionMapper mapper, AnimalRepository animals, AnimalAssetRepository assets,
                                   FarmRepository farms, MemberRepository members) {
        this.mapper = mapper;
        this.animals = animals;
        this.assets = assets;
        this.farms = farms;
        this.members = members;
    }

    // Callers hold the member lock so repeated or concurrent acquisitions register once.
    public void register(UUID farmId, UUID animalId) {
        mapper.register(farmId, animalId);
    }

    public record Entry(UUID id, String name, String description, boolean active, boolean hasImage,
                        boolean discovered) {
    }

    public record Group(UUID id, String name, List<Entry> animals) {
    }

    public List<Group> list(UUID memberId) {
        members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var discovered = new HashSet<UUID>();
        farms.findByMemberId(memberId).ifPresent(farm -> discovered.addAll(mapper.discoveredAnimalIds(farm.getId())));
        var registered = animals.findAll().stream().sorted(Comparator.comparing(Animal::getCode)).toList();
        var withImages = new HashSet<UUID>();
        assets.findAll().forEach(asset -> withImages.add(asset.getAnimalId()));
        return registered.stream().filter(a -> a.getParentAnimalId() == null)
                .sorted(Comparator.comparing(Animal::getName).thenComparing(Animal::getCode))
                .map(root -> {
                    var entries = new ArrayList<Entry>();
                    entries.add(entry(root, withImages, discovered));
                    registered.stream().filter(a -> root.getId().equals(a.getParentAnimalId()))
                            .forEach(a -> entries.add(entry(a, withImages, discovered)));
                    return new Group(root.getId(), root.getName(), entries);
                }).toList();
    }

    private Entry entry(Animal animal, Set<UUID> withImages, Set<UUID> discovered) {
        return new Entry(animal.getId(), animal.getName(), animal.getDescription(), animal.isActive(),
                withImages.contains(animal.getId()), discovered.contains(animal.getId()));
    }
}

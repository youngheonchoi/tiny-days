package com.tinydays.backend.controller.animal;

import com.tinydays.backend.service.animal.AnimalCollectionService;
import com.tinydays.backend.service.animal.AnimalShelterService;

import java.util.*;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/client/collection/animals")
public class ClientAnimalCollectionController {
    private final AnimalCollectionService collection;
    private final AnimalShelterService shelter;

    public ClientAnimalCollectionController(AnimalCollectionService collection, AnimalShelterService shelter) {
        this.collection = collection;
        this.shelter = shelter;
    }

    @GetMapping
    public List<AnimalCollectionService.Group> list(Authentication authentication) {
        return collection.list((UUID) authentication.getPrincipal());
    }

    @GetMapping("/{id}/image")
    public AnimalShelterService.Preview image(@PathVariable UUID id) {
        return shelter.collectionPreview(id);
    }
}

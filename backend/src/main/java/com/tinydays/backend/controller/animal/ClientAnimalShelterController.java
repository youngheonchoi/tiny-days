package com.tinydays.backend.controller.animal;

import com.tinydays.backend.service.animal.AnimalShelterService;

import java.util.*;

import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;

@RestController
@RequestMapping("/api/client/shelter/animals")
public class ClientAnimalShelterController {
    private final AnimalShelterService shelter;

    public ClientAnimalShelterController(AnimalShelterService shelter) {
        this.shelter = shelter;
    }

    @GetMapping
    public List<AnimalShelterService.Visitor> list(Authentication authentication) {
        return List.of();
    }

    @PostMapping("/{id}/adopt")
    public List<AnimalShelterService.Owned> adopt(Authentication authentication, @PathVariable UUID id) {
        throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.GONE, "새 동물은 농장에 도착하는 바구니에서 만날 수 있어요.");
    }

    @GetMapping("/{id}/image")
    public AnimalShelterService.Preview image(@PathVariable UUID id) {
        return shelter.preview(id);
    }
}

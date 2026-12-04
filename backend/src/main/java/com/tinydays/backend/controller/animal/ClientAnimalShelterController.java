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
        return shelter.list((UUID) authentication.getPrincipal());
    }

    @PostMapping("/{id}/adopt")
    public List<AnimalShelterService.Owned> adopt(Authentication authentication, @PathVariable UUID id) {
        try {
            return shelter.adopt((UUID) authentication.getPrincipal(), id);
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "동물 정보가 변경됐어요. 목록을 다시 확인해주세요.");
        }
    }

    @GetMapping("/{id}/image")
    public AnimalShelterService.Preview image(@PathVariable UUID id) {
        return shelter.preview(id);
    }
}

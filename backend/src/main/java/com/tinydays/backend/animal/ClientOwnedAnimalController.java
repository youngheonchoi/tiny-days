package com.tinydays.backend.animal;

import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/client/farm/animals")
public class ClientOwnedAnimalController {
    private final AnimalShelterService shelter;
    public ClientOwnedAnimalController(AnimalShelterService shelter) { this.shelter=shelter; }
    @GetMapping public List<AnimalShelterService.Owned> list(Authentication authentication) {
        return shelter.ownedList((UUID)authentication.getPrincipal());
    }
    @GetMapping("/{id}/image") public AnimalShelterService.Preview image(Authentication authentication,@PathVariable UUID id) {
        return shelter.ownedPreview((UUID)authentication.getPrincipal(),id);
    }
}

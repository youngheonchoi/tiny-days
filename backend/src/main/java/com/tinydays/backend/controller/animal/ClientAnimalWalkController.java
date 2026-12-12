package com.tinydays.backend.controller.animal;

import com.tinydays.backend.service.animal.WalkPlaceService;
import java.util.Base64;

import com.tinydays.backend.service.animal.AnimalCareService;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/client/farm/walks")
public class ClientAnimalWalkController {
    private final AnimalCareService care;
    private final WalkPlaceService places;
    public ClientAnimalWalkController(AnimalCareService care, WalkPlaceService places) { this.care=care; this.places=places; }
    public record Thumbnail(String image) {}
    @GetMapping("/places/{id}/thumbnail") public Thumbnail thumbnail(@PathVariable UUID id) {
        return new Thumbnail("data:image/png;base64,"+Base64.getEncoder().encodeToString(places.thumbnail(id,true)));
    }
    public record Start(UUID id, UUID placeId, UUID requestId) {}
    public record Return(UUID id, java.time.Instant endsAt) {}
    @PostMapping("/return") public AnimalCareService.WalkState returnWalk(Authentication auth, @RequestBody Return body) {
        if (body.id()==null || body.endsAt()==null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"돌아올 동물을 선택해주세요.");
        return care.returnWalk((UUID)auth.getPrincipal(),body.id(),body.endsAt());
    }
    @GetMapping public AnimalCareService.WalkState state(Authentication auth) { return care.walks((UUID)auth.getPrincipal()); }
    @PostMapping public AnimalCareService.WalkState start(Authentication auth, @RequestBody Start body) {
        if (body.id()==null || body.placeId()==null || body.requestId()==null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"산책할 동물과 장소를 선택해주세요.");
        return care.startWalk((UUID)auth.getPrincipal(),body.id(),body.placeId(),body.requestId());
    }
}

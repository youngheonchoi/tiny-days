package com.tinydays.backend.controller.animal;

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
    public ClientAnimalWalkController(AnimalCareService care) { this.care=care; }
    public record Start(UUID id, UUID placeId, UUID requestId) {}
    @GetMapping public AnimalCareService.WalkState state(Authentication auth) { return care.walks((UUID)auth.getPrincipal()); }
    @PostMapping public AnimalCareService.WalkState start(Authentication auth, @RequestBody Start body) {
        if (body.id()==null || body.placeId()==null || body.requestId()==null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"산책할 동물과 장소를 선택해주세요.");
        return care.startWalk((UUID)auth.getPrincipal(),body.id(),body.placeId(),body.requestId());
    }
}

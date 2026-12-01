package com.tinydays.backend.animal;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/client/shelter/intakes")
public class ClientShelterIntakeController {
    private final ShelterIntakeService service;
    public ClientShelterIntakeController(ShelterIntakeService service) { this.service=service; }
    public record Release(UUID id,String reason) {}
    @GetMapping public List<ShelterIntakeService.Entry> list(@RequestParam(defaultValue="0") int page) { return service.list(false,page); }
    @PostMapping public Map<String,String> release(Authentication authentication,@RequestBody Release request) {
        if(request.id()==null) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        service.release((UUID)authentication.getPrincipal(),request.id(),request.reason());
        return Map.of("message","동물을 보호소로 보냈어요.");
    }
}

package com.tinydays.backend.controller.farm;
import com.tinydays.backend.service.farm.AnimalBasketService;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/client/farm/baskets")
public class ClientAnimalBasketController {
    private final AnimalBasketService baskets;
    public ClientAnimalBasketController(AnimalBasketService baskets) { this.baskets=baskets; }
    @PostMapping("/visit") public AnimalBasketService.State visit(Authentication auth) { return baskets.visit((UUID)auth.getPrincipal()); }
    @PostMapping("/{id}/collect") public AnimalBasketService.State collect(Authentication auth,@PathVariable UUID id) { return baskets.collect((UUID)auth.getPrincipal(),id); }
    @PostMapping("/{id}/open") public AnimalBasketService.State open(Authentication auth,@PathVariable UUID id) { return baskets.open((UUID)auth.getPrincipal(),id); }
}

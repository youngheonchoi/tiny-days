package com.tinydays.backend.controller.farm;

import com.tinydays.backend.service.farm.FarmGiftService;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/client/farm/gifts")
public class ClientFarmGiftController {
    private final FarmGiftService gifts;

    public ClientFarmGiftController(FarmGiftService gifts) {
        this.gifts = gifts;
    }

    @PostMapping("/visit")
    public FarmGiftService.State visit(Authentication auth) {
        return gifts.visit((UUID) auth.getPrincipal());
    }

    @PostMapping("/{id}/collect")
    public FarmGiftService.State collect(Authentication auth, @PathVariable UUID id) {
        return gifts.collect((UUID) auth.getPrincipal(), id);
    }
}

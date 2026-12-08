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
        throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.GONE, "선물이 동물 바구니로 바뀌었어요. 앱을 업데이트해주세요.");
    }

    @PostMapping("/{id}/collect")
    public FarmGiftService.State collect(Authentication auth, @PathVariable UUID id) {
        throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.GONE, "선물이 동물 바구니로 바뀌었어요. 앱을 업데이트해주세요.");
    }
}

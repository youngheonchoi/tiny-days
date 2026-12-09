package com.tinydays.backend.controller.animal;

import com.tinydays.backend.service.animal.AnimalCareService;
import com.tinydays.backend.service.animal.AnimalShelterService;

import java.util.*;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/client/farm/animals")
public class ClientOwnedAnimalController {
    private final AnimalShelterService shelter;
    private final AnimalCareService care;
    private final com.tinydays.backend.storage.AnimalAssetStorage storage;

    public ClientOwnedAnimalController(AnimalShelterService shelter, AnimalCareService care, com.tinydays.backend.storage.AnimalAssetStorage storage) {
        this.shelter = shelter;
        this.care = care;
        this.storage = storage;
    }

    @GetMapping
    public List<AnimalCareService.State> list(Authentication authentication) {
        return care.list((UUID) authentication.getPrincipal());
    }

    public record Action(UUID itemId) {
    }

    public record AnimalName(String name) {
    }

    public record Purchase(UUID itemId, UUID requestId) {
    }

    @PostMapping("/{id}/name")
    public AnimalCareService.Result nameAnimal(Authentication authentication, @PathVariable UUID id, @RequestBody AnimalName body) {
        return care.nameAnimal((UUID) authentication.getPrincipal(), id, body.name());
    }

    @PostMapping("/{id}/{action:feed|pet|heal|toy|grow}")
    public AnimalCareService.Result act(Authentication authentication, @PathVariable UUID id, @PathVariable String action, @RequestBody Action body) {
        return care.act((UUID) authentication.getPrincipal(), id, action, body.itemId());
    }

    @GetMapping("/shop")
    public List<AnimalCareService.ShopItem> shop(Authentication authentication) {
        return care.shop((UUID) authentication.getPrincipal());
    }

    @GetMapping("/equipment")
    public List<AnimalCareService.ShopItem> equipment(Authentication authentication) {
        return care.equipment((UUID) authentication.getPrincipal());
    }

    @GetMapping("/shop/{id}/image")
    public com.tinydays.backend.controller.world.ClientWorldController.FloorTile shopImage(@PathVariable UUID id) {
        var item = care.shopImage(id);
        try {
            return new com.tinydays.backend.controller.world.ClientWorldController.FloorTile(item.getName(), "data:image/png;base64," + Base64.getEncoder().encodeToString(storage.read(item.getObjectKey())), item.getImageWidth(), item.getFrameWidth(), item.getFrameHeight(), item.getFrameCount(), item.getFps());
        } catch (com.tinydays.backend.storage.StorageException ex) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "아이템 이미지를 불러오지 못했어요.");
        }
    }

    @PostMapping("/shop/buy")
    public List<AnimalCareService.ShopItem> buy(Authentication authentication, @RequestBody Purchase body) {
        if (body.itemId() == null || body.requestId() == null)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "구매 정보를 확인해주세요.");
        return care.buy((UUID) authentication.getPrincipal(), body.itemId(), body.requestId());
    }

    @GetMapping("/{id}/image")
    public AnimalShelterService.Preview image(Authentication authentication, @PathVariable UUID id) {
        return shelter.ownedPreview((UUID) authentication.getPrincipal(), id);
    }
}

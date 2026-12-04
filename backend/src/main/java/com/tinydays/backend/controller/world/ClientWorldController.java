package com.tinydays.backend.controller.world;

import com.tinydays.backend.service.farm.DecorationService;
import com.tinydays.backend.service.farm.FarmTileService;
import com.tinydays.backend.storage.AnimalAssetStorage;
import com.tinydays.backend.storage.StorageException;

import java.util.Base64;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class ClientWorldController {
    private final FarmTileService tiles;
    private final AnimalAssetStorage storage;
    private final DecorationService decorations;

    public ClientWorldController(FarmTileService tiles, AnimalAssetStorage storage, DecorationService decorations) {
        this.tiles = tiles;
        this.storage = storage;
        this.decorations = decorations;
    }

    @GetMapping("/api/client/farm/tiles")
    public List<FarmTileService.Tile> inventory(Authentication authentication) {
        return tiles.list((UUID) authentication.getPrincipal());
    }

    @PostMapping("/api/client/farm/tiles/{id}/equip")
    public List<FarmTileService.Tile> equip(Authentication authentication, @PathVariable UUID id) {
        return tiles.equip((UUID) authentication.getPrincipal(), id);
    }

    public record FloorTile(String name, String imageDataUrl, Integer imageWidth, Integer frameWidth,
                            Integer frameHeight, Integer frameCount, Integer fps) {
    }

    @GetMapping("/api/client/farm/inventory/{id}/image")
    public FloorTile inventoryImage(Authentication authentication, @PathVariable UUID id) {
        var item = tiles.image((UUID) authentication.getPrincipal(), id);
        try {
            return new FloorTile(item.getName(), "data:image/png;base64," + Base64.getEncoder().encodeToString(storage.read(item.getObjectKey())),
                    item.getImageWidth(), item.getFrameWidth(), item.getFrameHeight(), item.getFrameCount(), item.getFps());
        } catch (StorageException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "아이템 이미지를 불러오지 못했어요.");
        }
    }

    @GetMapping("/api/client/farm/decorations")
    public DecorationService.State decorations(Authentication authentication) {
        return decorations.state((UUID) authentication.getPrincipal());
    }

    @GetMapping("/api/client/farm/decorations/items/{id}/image")
    public FloorTile decorationImage(Authentication authentication, @PathVariable UUID id) {
        var item = decorations.image((UUID) authentication.getPrincipal(), id);
        try {
            return new FloorTile(item.getName(), "data:image/png;base64," + Base64.getEncoder().encodeToString(storage.read(item.getObjectKey())),
                    item.getImageWidth(), item.getFrameWidth(), item.getFrameHeight(), item.getFrameCount(), item.getFps());
        } catch (StorageException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "장식 이미지를 불러오지 못했어요.");
        }
    }

    public record PlaceRequest(UUID id, UUID itemId, Double position) {
    }

    public record MoveRequest(Double position, Long version) {
    }

    public record RemoveRequest(Long version) {
    }

    @PostMapping("/api/client/farm/decorations")
    public DecorationService.State place(Authentication authentication, @RequestBody PlaceRequest request) {
        if (request.id() == null || request.itemId() == null || request.position() == null) throw invalidPlacement();
        return decorations.place((UUID) authentication.getPrincipal(), request.id(), request.itemId(), request.position());
    }

    @PostMapping("/api/client/farm/decorations/{id}/move")
    public DecorationService.State move(Authentication authentication, @PathVariable UUID id, @RequestBody MoveRequest request) {
        if (request.position() == null || request.version() == null) throw invalidPlacement();
        return decorations.move((UUID) authentication.getPrincipal(), id, request.position(), request.version());
    }

    @PostMapping("/api/client/farm/decorations/{id}/remove")
    public DecorationService.State remove(Authentication authentication, @PathVariable UUID id, @RequestBody RemoveRequest request) {
        if (request.version() == null) throw invalidPlacement();
        return decorations.remove((UUID) authentication.getPrincipal(), id, request.version());
    }

    private ResponseStatusException invalidPlacement() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "배치 요청을 확인해주세요.");
    }

    @GetMapping("/api/client/floor")
    public FloorTile floor(Authentication authentication) {
        var equipped = tiles.equipped((UUID) authentication.getPrincipal());
        if (equipped.isEmpty() || equipped.get().getObjectKey() == null)
            return new FloorTile(null, null, null, null, null, null, null);
        var tile = equipped.get();
        try {
            byte[] image = storage.read(tile.getObjectKey());
            return new FloorTile(tile.getName(), "data:image/png;base64," + Base64.getEncoder().encodeToString(image), tile.getImageWidth(), tile.getFrameWidth(), tile.getFrameHeight(), tile.getFrameCount(), tile.getFps());
        } catch (StorageException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "농장 바닥 이미지를 불러오지 못했어요.");
        }
    }
}

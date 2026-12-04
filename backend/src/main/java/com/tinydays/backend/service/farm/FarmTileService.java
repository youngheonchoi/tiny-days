package com.tinydays.backend.service.farm;

import com.tinydays.backend.entity.farm.Farm;
import com.tinydays.backend.entity.farm.FarmInventoryItem;
import com.tinydays.backend.entity.farm.InventoryCategory;
import com.tinydays.backend.entity.world.WorldAsset;
import com.tinydays.backend.mapper.farm.DecorationPlacementRepository;
import com.tinydays.backend.mapper.farm.FarmInventoryRepository;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.farm.FarmTileMapper;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.mapper.world.WorldAssetRepository;

import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class FarmTileService {
    private final FarmTileMapper mapper;
    private final FarmRepository farms;
    private final FarmInventoryRepository inventory;
    private final WorldAssetRepository assets;
    private final MemberRepository members;
    private final DecorationPlacementRepository placements;
    private final com.tinydays.backend.mapper.animal.FarmAnimalRepository animals;

    public FarmTileService(FarmRepository farms, FarmInventoryRepository inventory, WorldAssetRepository assets, MemberRepository members, DecorationPlacementRepository placements, com.tinydays.backend.mapper.animal.FarmAnimalRepository animals, FarmTileMapper mapper) {
        this.farms = farms;
        this.inventory = inventory;
        this.assets = assets;
        this.members = members;
        this.placements = placements;
        this.animals = animals;
        this.mapper = mapper;
    }

    private boolean usable(WorldAsset asset) {
        return asset.getType().equals("MAP_TILE") && asset.isActive();
    }

    @Transactional
    public void grantDefault(Farm farm) {
        var selected = assets.findByDefaultTileTrue().filter(this::usable);
        if (selected.isEmpty()) return;
        var asset = selected.get();
        if (!inventory.existsByFarmIdAndWorldAssetId(farm.getId(), asset.getId())) {
            inventory.saveAndFlush(new FarmInventoryItem(farm.getId(), asset.getId()));
        }
        farm.equipTile(asset.getId());
    }

    public record Tile(UUID id, String code, String name, InventoryCategory category, boolean equipped, String quantity,
                       String placed, String available, String description, boolean active, boolean hasImage,
                       String imageVersion, String grade, int intimacyGain) {
    }

    public List<Tile> list(UUID memberId) {
        var farm = farms.findByMemberId(memberId);
        if (farm.isEmpty()) return List.of();
        var owned = inventory.findAllByFarmId(farm.get().getId());
        var quantities = new HashMap<UUID, Long>();
        owned.forEach(item -> quantities.put(item.getWorldAssetId(), item.getQuantity()));
        var counts = new HashMap<UUID, Long>();
        placements.findAllByFarmId(farm.get().getId()).forEach(p -> counts.merge(p.getItemId(), 1L, Long::sum));
        animals.findByFarmId(farm.get().getId()).stream().filter(a -> a.getToyItemId() != null).forEach(a -> counts.merge(a.getToyItemId(), 1L, Long::sum));
        var definitions = new HashMap<UUID, Map<String, Object>>();
        mapper.ownedToyDefinitions(farm.get().getId()).forEach(row -> definitions.put((UUID) row.get("item_id"), row));
        return assets.findAllById(quantities.keySet()).stream().map(a -> new Tile(a.getId(), a.getCode(), a.getName(), category(a.getType()), a.getId().equals(farm.get().getEquippedMapAssetId()), Long.toString(quantities.get(a.getId())), Long.toString(counts.getOrDefault(a.getId(), 0L)), Long.toString(Math.max(0, quantities.get(a.getId()) - counts.getOrDefault(a.getId(), 0L))), a.getDescription(), a.isActive(), a.getObjectKey() != null, Long.toString(a.getVersion()), (String) definitions.getOrDefault(a.getId(), Map.of("grade", "", "intimacy_gain", 0)).get("grade"), ((Number) definitions.getOrDefault(a.getId(), Map.of("grade", "", "intimacy_gain", 0)).get("intimacy_gain")).intValue()))
                .sorted(Comparator.comparing(Tile::code)).toList();
    }

    private InventoryCategory category(String type) {
        return switch (type) {
            case "STRUCTURE" -> InventoryCategory.DECORATION;
            case "MAP_TILE" -> InventoryCategory.FLOOR;
            case "TOY" -> InventoryCategory.TOY;
            default -> throw new IllegalArgumentException("Unknown item type");
        };
    }

    public WorldAsset image(UUID memberId, UUID itemId) {
        var farm = farms.findByMemberId(memberId).orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        if (!inventory.existsByFarmIdAndWorldAssetId(farm.getId(), itemId))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return assets.findById(itemId).filter(a -> a.getObjectKey() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "아이템 이미지가 없습니다."));
    }

    @Transactional
    public List<Tile> equip(UUID memberId, UUID assetId) {
        members.lockById(memberId).filter(m -> m.isActive()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var farm = farms.findByMemberId(memberId).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "농장을 먼저 생성해주세요."));
        if (!inventory.existsByFarmIdAndWorldAssetId(farm.getId(), assetId))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "보유한 타일만 적용할 수 있습니다.");
        var asset = assets.findById(assetId).filter(this::usable).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "현재 적용할 수 없는 타일입니다."));
        farm.equipTile(asset.getId());
        farms.flush();
        return list(memberId);
    }

    public Optional<WorldAsset> equipped(UUID memberId) {
        var farm = farms.findByMemberId(memberId);
        if (farm.isEmpty() || farm.get().getEquippedMapAssetId() == null) return Optional.empty();
        UUID id = farm.get().getEquippedMapAssetId();
        if (!inventory.existsByFarmIdAndWorldAssetId(farm.get().getId(), id)) return Optional.empty();
        return assets.findById(id).filter(this::usable);
    }
}

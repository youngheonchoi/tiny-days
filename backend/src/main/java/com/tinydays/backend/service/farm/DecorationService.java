package com.tinydays.backend.service.farm;

import com.tinydays.backend.entity.farm.DecorationPlacement;
import com.tinydays.backend.entity.world.WorldAsset;
import com.tinydays.backend.mapper.farm.DecorationPlacementRepository;
import com.tinydays.backend.mapper.farm.FarmInventoryRepository;
import com.tinydays.backend.mapper.farm.FarmRepository;
import com.tinydays.backend.mapper.member.MemberRepository;
import com.tinydays.backend.mapper.world.WorldAssetRepository;

import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class DecorationService {
    private final FarmRepository farms;
    private final FarmInventoryRepository inventory;
    private final WorldAssetRepository assets;
    private final MemberRepository members;
    private final DecorationPlacementRepository placements;

    public DecorationService(FarmRepository farms, FarmInventoryRepository inventory, WorldAssetRepository assets,
                             MemberRepository members, DecorationPlacementRepository placements) {
        this.farms = farms;
        this.inventory = inventory;
        this.assets = assets;
        this.members = members;
        this.placements = placements;
    }

    public record Placed(UUID id, UUID itemId, double position, long version) {
    }

    public record Item(UUID id, String name, boolean active, boolean hasImage, String quantity, String placed,
                       String available, String imageVersion) {
    }

    public record State(List<Placed> placements, List<Item> items) {
    }

    private UUID farm(UUID member) {
        return farms.findByMemberId(member).orElseThrow(() -> error(HttpStatus.CONFLICT, "농장을 먼저 만들어주세요.")).getId();
    }

    private void lock(UUID member) {
        members.lockById(member).filter(m -> m.isActive()).orElseThrow(() -> error(HttpStatus.UNAUTHORIZED, "다시 로그인해주세요."));
    }

    private ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }

    private void position(double value) {
        if (!Double.isFinite(value) || value < 0 || value > 1) throw error(HttpStatus.BAD_REQUEST, "배치 위치를 확인해주세요.");
    }

    public State state(UUID member) {
        if (farms.findByMemberId(member).isEmpty()) return new State(List.of(), List.of());
        UUID farm = farm(member);
        var placed = placements.findAllByFarmId(farm);
        var counts = new HashMap<UUID, Long>();
        placed.forEach(p -> counts.merge(p.getItemId(), 1L, Long::sum));
        var owned = new HashMap<UUID, Long>();
        inventory.findAllByFarmId(farm).forEach(i -> owned.put(i.getWorldAssetId(), i.getQuantity()));
        var items = assets.findAllById(owned.keySet()).stream().filter(a -> a.getType().equals("STRUCTURE"))
                .map(a -> new Item(a.getId(), a.getName(), a.isActive(), a.getObjectKey() != null, Long.toString(owned.get(a.getId())),
                        Long.toString(counts.getOrDefault(a.getId(), 0L)), Long.toString(Math.max(0, owned.get(a.getId()) - counts.getOrDefault(a.getId(), 0L))), Long.toString(a.getVersion())))
                .sorted(Comparator.comparing(Item::name)).toList();
        return new State(placed.stream().sorted(Comparator.comparing(DecorationPlacement::getId))
                .map(p -> new Placed(p.getId(), p.getItemId(), p.getPosition(), p.getVersion())).toList(), items);
    }

    public WorldAsset image(UUID member, UUID item) {
        UUID farm = farm(member);
        if (!inventory.existsByFarmIdAndWorldAssetId(farm, item))
            throw error(HttpStatus.FORBIDDEN, "보유한 장식만 사용할 수 있어요.");
        return assets.findById(item).filter(a -> a.getType().equals("STRUCTURE") && a.getObjectKey() != null)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "장식 이미지를 찾을 수 없어요."));
    }

    @Transactional
    public State place(UUID member, UUID id, UUID item, double x) {
        position(x);
        lock(member);
        UUID farm = farm(member);
        // A client-generated ID makes retrying a placement request idempotent.
        var previous = placements.findById(id);
        if (previous.isPresent()) {
            if (!previous.get().getFarmId().equals(farm) || !previous.get().getItemId().equals(item))
                throw error(HttpStatus.CONFLICT, "배치 요청을 다시 확인해주세요.");
            return state(member);
        }
        var owned = inventory.findByFarmIdAndWorldAssetId(farm, item)
                .orElseThrow(() -> error(HttpStatus.FORBIDDEN, "보유한 장식만 배치할 수 있어요."));
        var asset = assets.findById(item).filter(a -> a.getType().equals("STRUCTURE") && a.isActive() && a.getObjectKey() != null)
                .orElseThrow(() -> error(HttpStatus.CONFLICT, "현재 배치할 수 없는 장식이에요."));
        if (placements.countByFarmIdAndItemId(farm, asset.getId()) >= owned.getQuantity())
            throw error(HttpStatus.CONFLICT, "배치할 수 있는 수량이 없어요.");
        placements.saveAndFlush(new DecorationPlacement(id, farm, item, x));
        return state(member);
    }

    private DecorationPlacement ownedPlacement(UUID member, UUID id, long version) {
        UUID farm = farm(member);
        var placement = placements.findById(id).filter(p -> p.getFarmId().equals(farm))
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "배치된 장식을 찾을 수 없어요."));
        if (placement.getVersion() != version) throw error(HttpStatus.CONFLICT, "배치가 변경됐어요. 새로 확인해주세요.");
        return placement;
    }

    @Transactional
    public State move(UUID member, UUID id, double x, long version) {
        position(x);
        lock(member);
        var placement = ownedPlacement(member, id, version);
        placement.move(x);
        placements.flush();
        return state(member);
    }

    @Transactional
    public State remove(UUID member, UUID id, long version) {
        lock(member);
        var placement = ownedPlacement(member, id, version);
        placements.delete(placement);
        placements.flush();
        return state(member);
    }
}

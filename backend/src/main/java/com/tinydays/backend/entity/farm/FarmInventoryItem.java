package com.tinydays.backend.entity.farm;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gm_inventory", uniqueConstraints = @UniqueConstraint(columnNames = {"farm_id", "item_id"}))
public class FarmInventoryItem {
    @Id
    @Column(name = "inventory_id")
    private UUID id;
    @Column(name = "farm_id", nullable = false)
    private UUID farmId;
    @Column(name = "item_id", nullable = false)
    private UUID worldAssetId;
    @Column(name = "reg_dtm", nullable = false)
    private Instant createdAt;
    @Column(name = "asset_type", nullable = false, length = 16)
    private String assetType;
    @Column(nullable = false)
    private long quantity;

    protected FarmInventoryItem() {
    }

    public FarmInventoryItem(UUID farmId, UUID assetId) {
        this(farmId, assetId, "MAP_TILE", 1);
    }

    public FarmInventoryItem(UUID farmId, UUID itemId, String type, long quantity) {
        if (quantity <= 0 || ("MAP_TILE".equals(type) && quantity != 1))
            throw new IllegalArgumentException("Invalid item quantity");
        id = UUID.randomUUID();
        this.farmId = farmId;
        worldAssetId = itemId;
        assetType = type;
        this.quantity = quantity;
        createdAt = Instant.now();
    }

    public long getQuantity() {
        return quantity;
    }

    public UUID getWorldAssetId() {
        return worldAssetId;
    }

    public void addOne() {
        quantity = Math.addExact(quantity, 1);
    }

    public void addQuantity(long amount) {
        if (amount <= 0 || "MAP_TILE".equals(assetType)) throw new IllegalArgumentException("Invalid item quantity");
        quantity = Math.addExact(quantity, amount);
    }

    public void consumeOne() {
        if (quantity <= 1) throw new IllegalStateException("Delete the last item instead");
        quantity--;
    }
}

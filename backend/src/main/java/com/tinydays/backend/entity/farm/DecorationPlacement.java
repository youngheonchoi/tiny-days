package com.tinydays.backend.entity.farm;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gm_decoration_placement")
public class DecorationPlacement {
    @Id
    @Column(name = "placement_id")
    private UUID id;
    @Column(name = "farm_id", nullable = false)
    private UUID farmId;
    @Column(name = "item_id", nullable = false)
    private UUID itemId;
    @Column(nullable = false)
    private double position;
    @Version
    private long version;
    @Column(name = "reg_dtm", nullable = false)
    private Instant createdAt;

    protected DecorationPlacement() {
    }

    public DecorationPlacement(UUID id, UUID farmId, UUID itemId, double position) {
        this.id = id;
        this.farmId = farmId;
        this.itemId = itemId;
        this.position = position;
        createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getFarmId() {
        return farmId;
    }

    public UUID getItemId() {
        return itemId;
    }

    public double getPosition() {
        return position;
    }

    public long getVersion() {
        return version;
    }

    public void move(double position) {
        this.position = position;
    }
}

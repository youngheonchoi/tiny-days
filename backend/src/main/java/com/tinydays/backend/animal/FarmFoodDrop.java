package com.tinydays.backend.animal;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="gm_food_drop")
public class FarmFoodDrop {
    @Id @Column(name="food_drop_id") private UUID id;
    @Column(name="farm_id",nullable=false) private UUID farmId;
    @Column(name="item_id",nullable=false) private UUID itemId;
    @Column(name="position_x",nullable=false) private double position;
    @Column(name="start_y",nullable=false) private double startY;
    @Column(nullable=false,length=12) private String status="ACTIVE";
    @Column(name="consumed_by") private UUID consumedBy;
    @Column(name="reg_dtm",nullable=false) private Instant createdAt;
    @Column(name="expires_dtm",nullable=false) private Instant expiresAt;
    protected FarmFoodDrop() {}
    public FarmFoodDrop(UUID id,UUID farmId,UUID itemId,double position,double startY,Instant now) {
        this.id=id; this.farmId=farmId; this.itemId=itemId; this.position=position; this.startY=startY;
        createdAt=now; expiresAt=now.plusSeconds(60);
    }
    public UUID getId() { return id; }
    public UUID getFarmId() { return farmId; }
    public UUID getItemId() { return itemId; }
    public double getPosition() { return position; }
    public double getStartY() { return startY; }
    public String getStatus() { return status; }
    public UUID getConsumedBy() { return consumedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void eat(UUID animal) { status="EATEN"; consumedBy=animal; }
    public void reclaim() { status="RETURNED"; }
}

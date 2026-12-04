package com.tinydays.backend.entity.animal;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;
import java.util.Comparator;

@Entity
@Table(name = "gm_animal_asset", uniqueConstraints = {
        @UniqueConstraint(name = "uq_gm_animal_asset_animal_id_growth_stage_action_code", columnNames = {"animal_id", "growth_stage", "action_code"}),
        @UniqueConstraint(name = "uq_gm_animal_asset_object_key", columnNames = "object_key")
}, indexes = @Index(name = "idx_gm_animal_asset_animal_id", columnList = "animal_id"))
public class AnimalAsset {
    // Old stage columns remain readable for existing installations; gameplay uses one common asset.
    public static final Comparator<AnimalAsset> DISPLAY_ORDER = Comparator
            .comparingInt((AnimalAsset a) -> switch (a.getAction()) {
                case SHEET -> 0;
                case IDLE -> 1;
                case WALK -> 2;
                default -> 3;
            })
            .thenComparingInt(AnimalAsset::getGrowthStage).thenComparing(AnimalAsset::getId);
    @Id
    @Column(name = "animal_asset_id", nullable = false)
    private UUID id;
    @Column(name = "animal_id", nullable = false)
    private UUID animalId;
    @Column(name = "growth_stage", nullable = false)
    private int growthStage;
    @Enumerated(EnumType.STRING)
    @Column(name = "action_code", nullable = false, length = 16)
    private AnimalAction action;
    @Column(name = "object_key", nullable = false, length = 240)
    private String objectKey;
    @Column(name = "image_width", nullable = false)
    private int imageWidth;
    @Column(name = "image_height", nullable = false)
    private int imageHeight;
    @Column(name = "frame_width", nullable = false)
    private int frameWidth;
    @Column(name = "frame_height", nullable = false)
    private int frameHeight;
    @Column(name = "frame_count", nullable = false)
    private int frameCount;
    @Column(nullable = false)
    private int fps;
    @Column(name = "byte_size", nullable = false)
    private long byteSize;
    @Column(name = "animation_json", columnDefinition = "text")
    private String animationJson;
    @Version
    private long version;
    @Column(name = "reg_dtm", nullable = false)
    private Instant createdAt;
    @Column(name = "mod_dtm", nullable = false)
    private Instant updatedAt;

    protected AnimalAsset() {
    }

    public AnimalAsset(UUID animalId, int growthStage, AnimalAction action) {
        this.id = UUID.randomUUID();
        this.animalId = animalId;
        this.growthStage = growthStage;
        this.action = action;
        this.createdAt = Instant.now();
    }

    public void replace(String objectKey, int imageWidth, int imageHeight, int frameWidth, int frameHeight, int frameCount, int fps, long byteSize) {
        this.objectKey = objectKey;
        this.imageWidth = imageWidth;
        this.imageHeight = imageHeight;
        this.frameWidth = frameWidth;
        this.frameHeight = frameHeight;
        this.frameCount = frameCount;
        this.fps = fps;
        this.byteSize = byteSize;
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getAnimalId() {
        return animalId;
    }

    public int getGrowthStage() {
        return growthStage;
    }

    public AnimalAction getAction() {
        return action;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public int getImageWidth() {
        return imageWidth;
    }

    public int getImageHeight() {
        return imageHeight;
    }

    public int getFrameWidth() {
        return frameWidth;
    }

    public int getFrameHeight() {
        return frameHeight;
    }

    public int getFrameCount() {
        return frameCount;
    }

    public int getFps() {
        return fps;
    }

    public long getByteSize() {
        return byteSize;
    }

    public String getAnimationJson() {
        return animationJson;
    }

    public void setAnimationJson(String json) {
        animationJson = json;
    }
}

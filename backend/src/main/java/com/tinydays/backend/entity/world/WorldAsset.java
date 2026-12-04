package com.tinydays.backend.entity.world;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gm_item", uniqueConstraints = {
        @UniqueConstraint(name = "uq_gm_world_asset_asset_type_code", columnNames = {"asset_type", "code"}),
        @UniqueConstraint(name = "uq_gm_world_asset_object_key", columnNames = "object_key")})
public class WorldAsset {
    @Id
    @Column(name = "item_id", nullable = false)
    private UUID id;
    @Column(name = "asset_type", nullable = false, length = 16)
    private String type;
    @Column(nullable = false, length = 50)
    private String code;
    @Column(nullable = false, length = 80)
    private String name;
    @Column(nullable = false, length = 1000)
    private String description;
    @Column(nullable = false)
    private boolean active;
    @Column(name = "default_tile")
    private Boolean defaultTile;
    @Column(name = "object_key", length = 240)
    private String objectKey;
    @Column(name = "image_width")
    private Integer imageWidth;
    @Column(name = "image_height")
    private Integer imageHeight;
    @Column(name = "frame_width")
    private Integer frameWidth;
    @Column(name = "frame_height")
    private Integer frameHeight;
    @Column(name = "frame_count")
    private Integer frameCount;
    private Integer fps;
    @Column(nullable = false)
    private long price;
    @Column(name = "byte_size")
    private Long byteSize;
    @Version
    private long version;
    @Column(name = "reg_dtm", nullable = false)
    private Instant createdAt;
    @Column(name = "mod_dtm", nullable = false)
    private Instant updatedAt;

    protected WorldAsset() {
    }

    public WorldAsset(String type, String code, String name, String description, boolean active) {
        id = UUID.randomUUID();
        this.type = type;
        this.code = code;
        createdAt = Instant.now();
        update(name, description, active);
    }

    public void update(String name, String description, boolean active) {
        this.name = name;
        this.description = description;
        this.active = active;
        updatedAt = Instant.now();
    }

    public void replace(String key, int width, int height, int fw, int fh, int count, int fps, long bytes) {
        objectKey = key;
        imageWidth = width;
        imageHeight = height;
        frameWidth = fw;
        frameHeight = fh;
        frameCount = count;
        this.fps = fps;
        byteSize = bytes;
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getType() {
        return type;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isDefaultTile() {
        return Boolean.TRUE.equals(defaultTile);
    }

    public void setDefaultTile(boolean selected) {
        defaultTile = selected ? Boolean.TRUE : null;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public Integer getImageWidth() {
        return imageWidth;
    }

    public Integer getImageHeight() {
        return imageHeight;
    }

    public Integer getFrameWidth() {
        return frameWidth;
    }

    public Integer getFrameHeight() {
        return frameHeight;
    }

    public Integer getFrameCount() {
        return frameCount;
    }

    public Integer getFps() {
        return fps;
    }

    public Long getByteSize() {
        return byteSize;
    }

    public long getPrice() {
        return price;
    }

    public void setPrice(long value) {
        price = value;
    }

    public long getVersion() {
        return version;
    }
}

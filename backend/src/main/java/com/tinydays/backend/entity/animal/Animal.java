package com.tinydays.backend.entity.animal;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gm_animal", uniqueConstraints = @UniqueConstraint(name = "uq_gm_animal_code", columnNames = "code"))
public class Animal {
    @Id
    @Column(name = "animal_id", nullable = false)
    private UUID id;
    @Column(nullable = false, length = 50)
    private String code;
    @Column(nullable = false, length = 80)
    private String name;
    @Column(nullable = false, length = 1000)
    private String description;
    @Column(nullable = false)
    private boolean active;
    @Column(name = "parent_animal_id")
    private UUID parentAnimalId;
    @Column(name = "evolution_weight", nullable = false)
    private int evolutionWeight;
    @Column(name = "care_points", nullable = false)
    private long carePoints;
    @Version
    private long version;
    @Column(name = "reg_dtm", nullable = false)
    private Instant createdAt;
    @Column(name = "mod_dtm", nullable = false)
    private Instant updatedAt;

    protected Animal() {
    }

    public Animal(String code, String name, String description, boolean active) {
        this.id = UUID.randomUUID();
        this.code = code;
        this.createdAt = Instant.now();
        update(name, description, active);
    }

    public void update(String name, String description, boolean active) {
        this.name = name;
        this.description = description;
        this.active = active;
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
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

    public long getVersion() {
        return version;
    }

    public UUID getParentAnimalId() {
        return parentAnimalId;
    }

    public int getEvolutionWeight() {
        return evolutionWeight;
    }

    public long getCarePoints() {
        return carePoints;
    }

    public void configureCare(long points) {
        carePoints = points;
    }

    public void configureEvolution(UUID parent, int weight) {
        parentAnimalId = parent;
        evolutionWeight = weight;
    }
}

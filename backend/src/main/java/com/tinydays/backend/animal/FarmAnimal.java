package com.tinydays.backend.animal;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="gm_farm_animal",uniqueConstraints=@UniqueConstraint(columnNames={"farm_id","animal_id"}))
public class FarmAnimal {
    @Id @Column(name="farm_animal_id") private UUID id;
    @Column(name="farm_id",nullable=false) private UUID farmId;
    @Column(name="animal_id",nullable=false) private UUID animalId;
    @Column(name="growth_stage",nullable=false) private int growthStage;
    @Column(name="reg_dtm",nullable=false) private Instant createdAt;
    protected FarmAnimal() {}
    public FarmAnimal(UUID farmId,UUID animalId) {
        id=UUID.randomUUID(); this.farmId=farmId; this.animalId=animalId; growthStage=1; createdAt=Instant.now();
    }
    public UUID getId() { return id; }
    public UUID getFarmId() { return farmId; }
    public UUID getAnimalId() { return animalId; }
    public int getGrowthStage() { return growthStage; }
}

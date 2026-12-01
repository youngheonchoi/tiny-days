package com.tinydays.backend.animal;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="gm_farm_animal")
public class FarmAnimal {
    @Id @Column(name="farm_animal_id") private UUID id;
    @Column(name="farm_id",nullable=false) private UUID farmId;
    @Column(name="animal_id",nullable=false) private UUID animalId;
    @Column(name="custom_name",length=20) private String customName;
    // Retained only for compatibility with already-applied database migrations.
    @Column(name="growth_stage",nullable=false) private int legacyGrowthStage=1;
    @Column(name="reg_dtm",nullable=false) private Instant createdAt;
    @Column(nullable=false) private int fullness=100;
    @Column(nullable=false) private int health=100;
    @Column(nullable=false) private int intimacy;
    @Column(name="state_check_dtm",nullable=false) private Instant checkedAt;
    @Column(name="last_pet_dtm") private Instant pettedAt;
    @Column(name="toy_item_id") private UUID toyItemId;
    protected FarmAnimal() {}
    @Column(nullable=false) private boolean sheltered;
    public boolean isSheltered() { return sheltered; }
    public void shelter() { sheltered=true; toyItemId=null; }
    public FarmAnimal(UUID farmId,UUID animalId) {
        id=UUID.randomUUID(); this.farmId=farmId; this.animalId=animalId; createdAt=Instant.now(); checkedAt=createdAt;
    }
    public UUID getId() { return id; }
    public UUID getFarmId() { return farmId; }
    public UUID getAnimalId() { return animalId; }
    public String getCustomName() { return customName; }
    public void setCustomName(String name) { customName=name; }
    public int getFullness() { return fullness; }
    public int getHealth() { return health; }
    public int getIntimacy() { return intimacy; }
    public Instant getCheckedAt() { return checkedAt; }
    public Instant getPettedAt() { return pettedAt; }
    public UUID getToyItemId() { return toyItemId; }
    public void equipToy(UUID id) { toyItemId=id; }
    public void advance(Instant now) {
        long hours=java.time.Duration.between(checkedAt,now).toHours();
        if(hours<=0) return;
        long untilEmpty=(fullness+4L)/5;
        long starving=fullness==0 ? hours : Math.max(0,hours-untilEmpty+1);
        fullness=(int)Math.max(0,fullness-Math.min(hours,20)*5);
        health=(int)Math.max(0,health-Math.min(starving,10)*10);
        checkedAt=checkedAt.plusSeconds(hours*3600);
    }
    public boolean petReady(Instant now) { return pettedAt==null || !now.isBefore(pettedAt.plusSeconds(3600)); }
    public int pet(Instant now,int gain) {
        if(!petReady(now)) return 0;
        pettedAt=now;
        int earned=Math.min(gain,100-intimacy); intimacy+=earned; return earned;
    }
    public void feed() { fullness=100; }
    public void heal() { health=100; }
    public void evolve(UUID id) { animalId=id; }
}

package com.tinydays.backend.entity.animal;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gm_farm_animal")
public class FarmAnimal {
    @Id
    @Column(name = "farm_animal_id")
    private UUID id;
    @Column(name = "farm_id")
    private UUID farmId;
    @Column(name = "animal_id", nullable = false)
    private UUID animalId;
    @Column(name = "custom_name", length = 20)
    private String customName;
    // Retained only for compatibility with already-applied database migrations.
    @Column(name = "growth_stage", nullable = false)
    private int legacyGrowthStage = 1;
    @Column(name = "reg_dtm", nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private int fullness = 100;
    @Column(nullable = false)
    private int health = 100;
    @Column(nullable = false)
    private int intimacy;
    @Column(name = "state_check_dtm", nullable = false)
    private Instant checkedAt;
    @Column(name = "daily_state_check_dtm", nullable = false)
    private Instant dailyCheckedAt;
    @Column(name = "last_pet_dtm")
    private Instant pettedAt;
    @Column(name = "toy_item_id")
    private UUID toyItemId;
    @Column(name = "walk_end_dtm")
    private Instant walkEndsAt;

    @Column(name = "walk_fullness_cost")
    private Integer walkFullnessCost;
    @Column(name = "walk_intimacy_gain")
    private Integer walkIntimacyGain;

    public Instant getWalkEndsAt() { return walkEndsAt; }

    public boolean isWalking(Instant now) { return walkEndsAt != null && now.isBefore(walkEndsAt); }

    public void startWalk(Instant now, int fullnessCost, int intimacyGain, int durationMinutes) {
        if (fullnessCost < 0 || fullnessCost > 100 || intimacyGain < 0 || intimacyGain > 100)
            throw new IllegalArgumentException("산책 보상 설정을 확인해주세요.");
        if (durationMinutes < 1 || durationMinutes > 1440)
            throw new IllegalArgumentException("산책 소요 시간을 확인해주세요.");
        if (isWalking(now) || sheltered || health != 100 || fullness < 30)
            throw new IllegalStateException("산책 출발 조건을 확인해주세요.");
        checkedAt = now;
        walkEndsAt = now.plusSeconds(durationMinutes * 60L);
        walkFullnessCost = fullnessCost;
        walkIntimacyGain = intimacyGain;
    }

    protected FarmAnimal() {
    }

    public void returnEarly(Instant now) {
        walkEndsAt = null;
        walkFullnessCost = null;
        walkIntimacyGain = null;
        checkedAt = now;
    }

    @Column(nullable = false)
    private boolean sheltered;

    public boolean isSheltered() {
        return sheltered;
    }

    public void shelter() {
        sheltered = true;
        toyItemId = null;
    }

    public FarmAnimal(UUID farmId, UUID animalId) {
        id = UUID.randomUUID();
        this.farmId = farmId;
        this.animalId = animalId;
        createdAt = Instant.now();
        checkedAt = createdAt;
        dailyCheckedAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getFarmId() {
        return farmId;
    }

    public UUID getAnimalId() {
        return animalId;
    }

    public String getCustomName() {
        return customName;
    }

    public void setCustomName(String name) {
        customName = name;
    }

    public int getFullness() {
        return fullness;
    }

    public int getHealth() {
        return health;
    }

    public int getIntimacy() {
        return intimacy;
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }

    public Instant getDailyCheckedAt() {
        return dailyCheckedAt;
    }

    public Instant getPettedAt() {
        return pettedAt;
    }

    public UUID getToyItemId() {
        return toyItemId;
    }

    public void equipToy(UUID id) {
        toyItemId = id;
    }

    public void advance(Instant now) {
        // Midnight UTC is 09:00 in Korea. Replay each missed daily check in order.
        var next = dailyCheckedAt.truncatedTo(java.time.temporal.ChronoUnit.DAYS).plusSeconds(86400);
        while (!next.isAfter(now)) {
            advanceFullness(next);
            if (health == 0) intimacy = Math.max(0, intimacy - 3);
            else if (fullness == 0) health = Math.max(0, health - 20);
            if (health == 0 && intimacy == 0) break;
            next = next.plusSeconds(86400);
        }
        if (now.isAfter(dailyCheckedAt)) dailyCheckedAt = now;
        advanceFullness(now);
    }

    private void advanceFullness(Instant now) {
        if (walkEndsAt != null) {
            if (now.isBefore(walkEndsAt)) return;
            fullness = Math.max(0, fullness - walkFullnessCost);
            intimacy = Math.min(100, intimacy + walkIntimacyGain);
            checkedAt = walkEndsAt;
            walkEndsAt = null;
            walkFullnessCost = null;
            walkIntimacyGain = null;
        }
        long hours = java.time.Duration.between(checkedAt, now).toHours();
        if (hours <= 0) return;
        fullness = (int) Math.max(0, fullness - Math.min(hours, 20) * 5);
        checkedAt = checkedAt.plusSeconds(hours * 3600);
    }

    public boolean petReady(Instant now) {
        return pettedAt == null || !now.isBefore(pettedAt.plusSeconds(3600));
    }

    public int pet(Instant now, int gain) {
        if (!petReady(now)) return 0;
        pettedAt = now;
        int earned = Math.min(gain, 100 - intimacy);
        intimacy += earned;
        return earned;
    }

    public void feed() {
        fullness = 100;
    }

    public void heal() {
        health = 100;
    }

    public void evolve(UUID id) {
        animalId = id;
        intimacy = 0;
    }
}

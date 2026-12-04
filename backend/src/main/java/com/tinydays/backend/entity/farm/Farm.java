package com.tinydays.backend.entity.farm;

import jakarta.persistence.*;

import java.util.UUID;
import java.time.Instant;

@Entity
@Table(name = "gm_farm", uniqueConstraints = @UniqueConstraint(name = "uq_gm_farm_member_id", columnNames = "member_id"))
public class Farm {
    @Id
    @Column(name = "farm_id", nullable = false)
    private UUID id;
    @Column(name = "member_id", nullable = false)
    private UUID memberId;
    @Column(nullable = false, length = 20)
    private String name;
    @Column(name = "name_key", length = 20)
    private String nameKey;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private FarmGrade grade = FarmGrade.SEED;
    @Column(nullable = false)
    private long points;
    @Column(name = "total_earned_points", nullable = false)
    private long totalEarnedPoints;
    @Column(name = "experience_points", nullable = false)
    private long experiencePoints;
    @Version
    @Column(nullable = false)
    private long version;
    @Column(name = "equipped_map_asset_id")
    private UUID equippedMapAssetId;
    @Column(name = "reg_dtm", nullable = false)
    private Instant createdAt;

    protected Farm() {
    }

    public Farm(UUID memberId, String name) {
        id = UUID.randomUUID();
        this.memberId = memberId;
        this.name = name;
        this.nameKey = name;
        createdAt = Instant.now();
    }

    public String getName() {
        return name;
    }

    public FarmGrade getGrade() {
        return grade;
    }

    public long getPoints() {
        return points;
    }

    public long getTotalEarnedPoints() {
        return totalEarnedPoints;
    }

    public long getExperiencePoints() {
        return experiencePoints;
    }

    public long getVersion() {
        return version;
    }

    public UUID getId() {
        return id;
    }

    public UUID getEquippedMapAssetId() {
        return equippedMapAssetId;
    }

    public void equipTile(UUID assetId) {
        equippedMapAssetId = assetId;
    }

    public void rename(String name) {
        String value = name.strip();
        if (value.isEmpty() || value.length() > 10 || value.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("농장 이름은 1~10자로 입력해주세요.");
        if (!this.name.equals(value)) this.nameKey = value;
        this.name = value;
    }

    public void earnPoints(long amount) {
        if (amount <= 0) throw new IllegalArgumentException("획득 포인트는 양수여야 합니다.");
        long nextPoints = Math.addExact(points, amount);
        long nextTotal = Math.addExact(totalEarnedPoints, amount);
        points = nextPoints;
        totalEarnedPoints = nextTotal;
    }

    public void earnExperience(long amount) {
        if (amount <= 0) throw new IllegalArgumentException("획득 경험치는 양수여야 합니다.");
        long nextExperience = Math.addExact(experiencePoints, amount);
        var nextGrade = FarmGrade.forExperience(nextExperience);
        experiencePoints = nextExperience;
        if (nextGrade.ordinal() > grade.ordinal()) grade = nextGrade;
    }

    public void spendPoints(long amount) {
        if (amount <= 0 || amount > points) throw new IllegalArgumentException("사용 포인트와 잔액을 확인해주세요.");
        points -= amount;
    }
}

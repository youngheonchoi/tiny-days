package com.tinydays.backend.farm;

public enum FarmGrade {
    SEED("씨앗", 0),
    SPROUT("새싹", 100),
    LEAF("풀잎", 500),
    FLOWER("꽃", 1_500),
    TREE("나무", 5_000),
    FOREST("숲", 15_000),
    FIELD("들판", 35_000),
    RAINBOW("무지개", 75_000),
    STARLIGHT("별빛", 150_000),
    MOONLIGHT("달빛", 300_000),
    SUNLIGHT("햇빛", 600_000),
    PARADISE("낙원", 1_000_000);

    private final String displayName;
    private final long requiredPoints;

    FarmGrade(String displayName, long requiredPoints) {
        this.displayName = displayName;
        this.requiredPoints = requiredPoints;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getAnimalCapacity() {
        return (ordinal() + 1) * 3;
    }

    public long getRequiredPoints() {
        return requiredPoints;
    }

    public static FarmGrade forTotalPoints(long totalPoints) {
        if (totalPoints < 0) throw new IllegalArgumentException("누적 포인트는 음수일 수 없습니다.");
        var grades = values();
        for (int index = grades.length - 1; index >= 0; index--) {
            if (totalPoints >= grades[index].requiredPoints) return grades[index];
        }
        return SEED;
    }
}

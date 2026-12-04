package com.tinydays.backend.entity.farm;

public enum FarmGrade {
    SEED("씨앗", 0),
    SPROUT("새싹", 1_000),
    LEAF("풀잎", 20_000),
    FLOWER("꽃", 65_000),
    TREE("나무", 150_000),
    FOREST("숲", 300_000),
    FIELD("들판", 550_000),
    RAINBOW("무지개", 930_000),
    STARLIGHT("별빛", 1_480_000),
    MOONLIGHT("달빛", 2_240_000),
    SUNLIGHT("햇빛", 3_230_000),
    PARADISE("낙원", 4_620_000);

    private final String displayName;
    private final long requiredExperience;

    FarmGrade(String displayName, long requiredExperience) {
        this.displayName = displayName;
        this.requiredExperience = requiredExperience;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getAnimalCapacity() {
        return (ordinal() + 1) * 3;
    }

    public long getRequiredExperience() {
        return requiredExperience;
    }

    public static FarmGrade forExperience(long experience) {
        if (experience < 0) throw new IllegalArgumentException("누적 경험치는 음수일 수 없습니다.");
        var grades = values();
        for (int index = grades.length - 1; index >= 0; index--) {
            if (experience >= grades[index].requiredExperience) return grades[index];
        }
        return SEED;
    }
}

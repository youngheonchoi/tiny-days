package com.tinydays.backend.entity.animal;

public enum AnimalAction {
    IDLE("대기"), WALK("걷기"), EAT("먹기"), SLEEP("잠자기"), REACT("클릭 반응"), SHEET("PNG + JSON 통합 시트");
    private final String label;

    AnimalAction(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}

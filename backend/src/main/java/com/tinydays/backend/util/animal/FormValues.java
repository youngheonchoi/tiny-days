package com.tinydays.backend.util.animal;

import java.util.Map;

public final class FormValues {
    private FormValues() {
    }

    public static String text(Map<String, String> form, String key, String label, int min, int max) {
        String value = form.getOrDefault(key, "").strip();
        if (value.length() < min || value.length() > max)
            throw new IllegalArgumentException(label + "은(는) " + min + "~" + max + "자로 입력해주세요.");
        return value;
    }

    public static int number(Map<String, String> form, String key, String label, int min, int max) {
        try {
            int value = Integer.parseInt(form.getOrDefault(key, ""));
            if (value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException(label + "은(는) " + min + "~" + max + " 사이 정수로 입력해주세요.");
    }
}

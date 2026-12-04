package com.tinydays.backend.dto.auth;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class AccountOverviewDtos {
    private AccountOverviewDtos() {
    }

    public record Metric(String label, String value, String unit) {
    }

    public record Section(String title, List<Metric> metrics) {
    }

    public record Species(String name, long count) {
    }

    public record Activity(String title, String detail, Instant at) {
    }

    public record Overview(Map<String, Object> profile, String email, Instant joinedAt, Instant lastLoginAt,
                           Instant farmCreatedAt,
                           String nextGrade, String nextGradeExperience, String remainingExperience,
                           String experiencePoints, double gradeProgress, List<Section> sections, List<Species> species,
                           List<Activity> activities) {
    }
}

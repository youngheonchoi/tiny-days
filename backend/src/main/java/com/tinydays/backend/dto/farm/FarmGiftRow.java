package com.tinydays.backend.dto.farm;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record FarmGiftRow(LocalDate cycle, int count, int seconds, Instant lastVisit, UUID pending, Double position,
                          UUID lastCollected, Instant expiresAt) {
}

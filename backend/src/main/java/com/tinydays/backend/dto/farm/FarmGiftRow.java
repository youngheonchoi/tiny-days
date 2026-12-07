package com.tinydays.backend.dto.farm;
import java.time.LocalDate;
import java.util.UUID;
public record FarmGiftRow(LocalDate cycle, int count, UUID lastCollected) {}

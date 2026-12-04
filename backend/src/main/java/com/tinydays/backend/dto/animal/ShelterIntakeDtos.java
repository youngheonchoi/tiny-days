package com.tinydays.backend.dto.animal;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ShelterIntakeDtos {
    private ShelterIntakeDtos() {
    }

    public record Entry(UUID intakeId, UUID id, String name, String description, boolean active, boolean hasImage,
                        String reason, boolean published, long version, boolean adopted) {
    }

    public record ClientState(List<Entry> entries, boolean canAdopt, LocalDate visitDate) {
    }
}

package com.tinydays.backend.service.animal;



import java.time.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class ShelterCycleTests {
    @Test void cycleChangesExactlyAtNineInKorea() {
        assertThat(AnimalShelterService.visitDate(Instant.parse("2026-12-01T23:59:59.999999999Z")))
            .isEqualTo(LocalDate.of(2026,12,1));
        assertThat(AnimalShelterService.visitDate(Instant.parse("2026-12-02T00:00:00Z")))
            .isEqualTo(LocalDate.of(2026,12,2));
        assertThat(AnimalShelterService.visitDate(Instant.parse("2026-12-01T15:00:00Z")))
            .isEqualTo(LocalDate.of(2026,12,1));
    }
}

package com.portoajuda.aplicacao_osc.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class VolunteerDurationTest {
    @Test
    void minuteDurationsRoundTripThroughTheExistingDecimalHoursPrecision() {
        for (long minutes : new long[] {
                1, 30, 59, 60, 361, 750, 1439, 1440, 1545, 2160, 2205, 2430,
                VolunteerDuration.MAX_MINUTES
        }) {
            assertEquals(minutes, VolunteerDuration.toMinutes(VolunteerDuration.toHours(minutes)));
        }
    }

    @Test
    void existingDecimalValuesAreInterpretedToTheNearestMinute() {
        assertEquals(1, VolunteerDuration.toMinutes(new BigDecimal("0.01")));
        assertEquals(361, VolunteerDuration.toMinutes(new BigDecimal("6.01")));
        assertEquals(361, VolunteerDuration.toMinutes(new BigDecimal("6.02")));
        assertEquals(270, VolunteerDuration.toMinutes(new BigDecimal("4.50")));
        assertEquals("06:01", VolunteerDuration.format(new BigDecimal("6.02")));
    }

    @Test
    void rejectsDurationsOutsideTheExistingNumericCapacity() {
        assertThrows(IllegalArgumentException.class, () -> VolunteerDuration.toMinutes(null));
        assertThrows(IllegalArgumentException.class, () -> VolunteerDuration.toMinutes(new BigDecimal("-0.01")));
        assertThrows(IllegalArgumentException.class, () -> VolunteerDuration.toHours(-1));
        assertThrows(IllegalArgumentException.class, () -> VolunteerDuration.toHours(VolunteerDuration.MAX_MINUTES + 1));
        assertThrows(IllegalArgumentException.class, () -> VolunteerDuration.toMinutes(new BigDecimal("1000000.00")));
    }
}

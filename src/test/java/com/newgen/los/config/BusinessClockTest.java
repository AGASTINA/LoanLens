package com.newgen.los.config;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BusinessClockTest {
    @Test
    void allowsDateSimulationOnlyWhenExplicitlyEnabled() {
        BusinessClock liveClock = new BusinessClock(null);
        assertThrows(IllegalStateException.class,
                () -> liveClock.setSimulationDate(LocalDate.of(2026, 1, 1)));

        BusinessClock demoClock = new BusinessClock(null, true);
        demoClock.setSimulationDate(LocalDate.of(2026, 1, 1));
        assertEquals(LocalDate.of(2026, 1, 1), demoClock.today());
    }
}

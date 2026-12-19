package com.newgen.los.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverdueUtilityServiceTest {
    @Test
    void considersExactlyTwoCalendarDaysNotOverdue() {
        assertFalse(OverdueUtilityService.isOverdue(2));
    }

    @Test
    void considersThreeCalendarDaysOverdue() {
        assertTrue(OverdueUtilityService.isOverdue(3));
    }
}

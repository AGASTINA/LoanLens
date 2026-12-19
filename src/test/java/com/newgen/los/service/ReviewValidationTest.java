package com.newgen.los.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReviewValidationTest {
    @Test
    void requiresReviewerForEveryDecision() {
        assertThrows(IllegalArgumentException.class,
                () -> LoanService.validateReviewDecision(true, " ", null));
    }

    @Test
    void requiresReasonForRejectionAndAllowsReasonedDecision() {
        assertThrows(IllegalArgumentException.class,
                () -> LoanService.validateReviewDecision(false, "reviewer", ""));
        assertDoesNotThrow(() ->
                LoanService.validateReviewDecision(false, "reviewer", "Insufficient documents"));
    }
}

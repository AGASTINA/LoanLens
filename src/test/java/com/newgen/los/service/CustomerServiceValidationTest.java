package com.newgen.los.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CustomerServiceValidationTest {
    @Test
    void acceptsExactlyTenDigitsAndTrimsWhitespace() {
        assertEquals("0000000001", CustomerService.validateMobile(" 0000000001 "));
    }

    @Test
    void rejectsMissingNonDigitAndIncorrectLengthMobileNumbers() {
        assertThrows(IllegalArgumentException.class, () -> CustomerService.validateMobile(null));
        assertThrows(IllegalArgumentException.class, () -> CustomerService.validateMobile("123456789"));
        assertThrows(IllegalArgumentException.class, () -> CustomerService.validateMobile("12345A7890"));
    }
}

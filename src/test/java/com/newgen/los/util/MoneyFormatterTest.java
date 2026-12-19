package com.newgen.los.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MoneyFormatterTest {
    @Test
    void formatsIndianDigitGroupingAndTwoDecimalPlaces() {
        assertEquals("1,23,456.78", MoneyFormatter.format(new BigDecimal("123456.78")));
    }
}

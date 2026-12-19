package com.newgen.los.model;

import java.math.BigDecimal;

public record ProductRules(
        BigDecimal minimumAmount,
        BigDecimal maximumAmount,
        int minimumTenureMonths,
        int maximumTenureMonths,
        BigDecimal minimumMonthlyIncome,
        BigDecimal annualInterestRate) {
}

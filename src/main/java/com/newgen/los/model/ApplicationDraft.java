package com.newgen.los.model;

import java.math.BigDecimal;

public record ApplicationDraft(
        long customerId,
        LoanProduct product,
        String branchCode,
        String branchName,
        BigDecimal requestedAmount,
        int tenureMonths,
        BigDecimal monthlyIncome,
        BigDecimal existingMonthlyObligations) {
}

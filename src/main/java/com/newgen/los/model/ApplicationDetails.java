package com.newgen.los.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record ApplicationDetails(
        long applicationId,
        String applicationNumber,
        long customerId,
        String customerName,
        LocalDate customerDateOfBirth,
        String product,
        String branchCode,
        String branchName,
        BigDecimal requestedAmount,
        int tenureMonths,
        BigDecimal monthlyIncome,
        BigDecimal existingMonthlyObligations,
        BigDecimal annualInterestRate,
        BigDecimal proposedEmi,
        BigDecimal foirPercentage,
        Boolean eligible,
        String status,
        LocalDateTime submittedAt) {
}

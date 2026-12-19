package com.newgen.los.service;

import com.newgen.los.model.Assessment;
import com.newgen.los.model.ApplicationDraft;
import com.newgen.los.model.Customer;
import com.newgen.los.model.ProductRules;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;

public final class EligibilityService {
    private static final BigDecimal MAX_FOIR = new BigDecimal("50.0000");
    private static final MathContext CALCULATION_CONTEXT = MathContext.DECIMAL128;

    public Assessment assess(Customer customer, ApplicationDraft draft, ProductRules rules, LocalDate businessDate) {
        List<String> reasons = new ArrayList<>();
        int age = Period.between(customer.dateOfBirth(), businessDate).getYears();

        if (customer.dateOfBirth().isAfter(businessDate)) {
            reasons.add("Date of birth cannot be in the future");
        } else if (age < 21 || age > 60) {
            reasons.add("Customer age must be between 21 and 60 completed years");
        }
        if (draft.requestedAmount() == null || draft.requestedAmount().signum() <= 0) {
            reasons.add("Requested amount must be positive");
        } else if (draft.requestedAmount().compareTo(rules.minimumAmount()) < 0
                || draft.requestedAmount().compareTo(rules.maximumAmount()) > 0) {
            reasons.add("Requested amount must be between "
                    + rules.minimumAmount().toPlainString() + " and "
                    + rules.maximumAmount().toPlainString());
        }
        if (draft.tenureMonths() < rules.minimumTenureMonths()
                || draft.tenureMonths() > rules.maximumTenureMonths()) {
            reasons.add("Tenure must be between " + rules.minimumTenureMonths()
                    + " and " + rules.maximumTenureMonths() + " months");
        }
        if (draft.monthlyIncome() == null || draft.monthlyIncome().signum() <= 0) {
            reasons.add("Monthly net income must be positive");
        } else if (draft.monthlyIncome().compareTo(rules.minimumMonthlyIncome()) < 0) {
            reasons.add("Monthly net income is below the product minimum of "
                    + rules.minimumMonthlyIncome().toPlainString());
        }
        if (draft.existingMonthlyObligations() == null
                || draft.existingMonthlyObligations().signum() < 0) {
            reasons.add("Existing monthly obligations cannot be negative");
        }

        BigDecimal emi = null;
        BigDecimal foir = null;
        if (draft.requestedAmount() != null
                && draft.requestedAmount().signum() > 0
                && draft.tenureMonths() > 0
                && draft.monthlyIncome() != null
                && draft.monthlyIncome().signum() > 0
                && draft.existingMonthlyObligations() != null
                && draft.existingMonthlyObligations().signum() >= 0) {
            emi = calculateEmi(draft.requestedAmount(), rules.annualInterestRate(), draft.tenureMonths());
            foir = draft.existingMonthlyObligations()
                    .add(emi)
                    .multiply(new BigDecimal("100"))
                    .divide(draft.monthlyIncome(), 4, RoundingMode.HALF_UP);
            if (foir.compareTo(MAX_FOIR) > 0) {
                reasons.add("FOIR exceeds 50 percent (calculated " + foir.toPlainString() + "%)");
            }
        }
        return new Assessment(reasons.isEmpty(), emi, foir, List.copyOf(reasons));
    }

    public BigDecimal calculateEmi(BigDecimal principal, BigDecimal annualRate, int tenureMonths) {
        if (principal == null || principal.signum() <= 0) {
            throw new IllegalArgumentException("Principal must be positive");
        }
        if (annualRate == null || annualRate.signum() < 0) {
            throw new IllegalArgumentException("Annual interest rate cannot be negative");
        }
        if (tenureMonths <= 0) {
            throw new IllegalArgumentException("Tenure must be positive");
        }
        if (annualRate.signum() == 0) {
            return principal.divide(BigDecimal.valueOf(tenureMonths), 2, RoundingMode.HALF_UP);
        }
        BigDecimal monthlyRate = annualRate
                .divide(new BigDecimal("12"), CALCULATION_CONTEXT)
                .divide(new BigDecimal("100"), CALCULATION_CONTEXT);
        BigDecimal growth = BigDecimal.ONE.add(monthlyRate).pow(tenureMonths, CALCULATION_CONTEXT);
        BigDecimal numerator = principal.multiply(monthlyRate, CALCULATION_CONTEXT).multiply(growth, CALCULATION_CONTEXT);
        BigDecimal denominator = growth.subtract(BigDecimal.ONE, CALCULATION_CONTEXT);
        return numerator.divide(denominator, CALCULATION_CONTEXT).setScale(2, RoundingMode.HALF_UP);
    }
}

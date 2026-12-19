package com.newgen.los.service;

import com.newgen.los.model.ApplicationDraft;
import com.newgen.los.model.Assessment;
import com.newgen.los.model.Customer;
import com.newgen.los.model.LoanProduct;
import com.newgen.los.model.ProductRules;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EligibilityServiceTest {
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 1);
    private static final ProductRules PERSONAL = new ProductRules(
            new BigDecimal("50000"), new BigDecimal("500000"), 12, 60,
            new BigDecimal("20000"), new BigDecimal("12"));
    private static final ProductRules EDUCATION = new ProductRules(
            new BigDecimal("100000"), new BigDecimal("1000000"), 12, 84,
            new BigDecimal("15000"), new BigDecimal("10"));

    private final EligibilityService service = new EligibilityService();

    @Test
    void acceptsAgeBoundariesTwentyOneAndSixty() {
        assertTrue(assess(personalDraft(), customer(LocalDate.of(2005, 1, 1)), PERSONAL).eligible());
        assertTrue(assess(personalDraft(), customer(LocalDate.of(1966, 1, 1)), PERSONAL).eligible());
    }

    @Test
    void rejectsCustomersOutsideAgeBoundaries() {
        assertFalse(assess(personalDraft(), customer(LocalDate.of(2005, 1, 2)), PERSONAL).eligible());
        assertFalse(assess(personalDraft(), customer(LocalDate.of(1965, 1, 1)), PERSONAL).eligible());
    }

    @Test
    void rejectsFutureDateOfBirth() {
        Assessment assessment = assess(personalDraft(), customer(LocalDate.of(2027, 1, 1)), PERSONAL);
        assertFalse(assessment.eligible());
        assertTrue(assessment.reasons().stream().anyMatch(reason -> reason.contains("future")));
    }

    @Test
    void appliesPersonalLoanAmountTenureAndIncomeLimits() {
        assertTrue(assess(personalDraft(), customer(LocalDate.of(1990, 1, 1)), PERSONAL).eligible());
        assertContainsReason(draft("49999", 12, "20000", "0"), PERSONAL, "between 50000 and 500000");
        assertContainsReason(draft("500001", 12, "20000", "0"), PERSONAL, "between 50000 and 500000");
        assertContainsReason(draft("50000", 11, "20000", "0"), PERSONAL, "Tenure");
        assertContainsReason(draft("50000", 61, "20000", "0"), PERSONAL, "Tenure");
        assertContainsReason(draft("50000", 12, "19999", "0"), PERSONAL, "income");
    }

    @Test
    void appliesEducationLoanLimits() {
        ApplicationDraft valid = new ApplicationDraft(1, LoanProduct.EDUCATION, null, null,
                new BigDecimal("100000"), 84, new BigDecimal("15000"), BigDecimal.ZERO);
        assertTrue(assess(valid, customer(LocalDate.of(1990, 1, 1)), EDUCATION).eligible());
        ApplicationDraft belowMinimum = new ApplicationDraft(1, LoanProduct.EDUCATION, null, null,
                new BigDecimal("99999"), 84, new BigDecimal("15000"), BigDecimal.ZERO);
        assertFalse(assess(belowMinimum, customer(LocalDate.of(1990, 1, 1)), EDUCATION).eligible());
        ApplicationDraft aboveMaximumTenure = new ApplicationDraft(1, LoanProduct.EDUCATION, null, null,
                new BigDecimal("100000"), 85, new BigDecimal("15000"), BigDecimal.ZERO);
        assertFalse(assess(aboveMaximumTenure, customer(LocalDate.of(1990, 1, 1)), EDUCATION).eligible());
        ApplicationDraft aboveMaximumAmount = new ApplicationDraft(1, LoanProduct.EDUCATION, null, null,
                new BigDecimal("1000001"), 84, new BigDecimal("15000"), BigDecimal.ZERO);
        assertFalse(assess(aboveMaximumAmount, customer(LocalDate.of(1990, 1, 1)), EDUCATION).eligible());
        ApplicationDraft belowMinimumIncome = new ApplicationDraft(1, LoanProduct.EDUCATION, null, null,
                new BigDecimal("100000"), 84, new BigDecimal("14999"), BigDecimal.ZERO);
        assertFalse(assess(belowMinimumIncome, customer(LocalDate.of(1990, 1, 1)), EDUCATION).eligible());
    }

    @Test
    void foirOfExactlyFiftyPercentPassesAndAboveFiftyFails() {
        BigDecimal emi = service.calculateEmi(new BigDecimal("50000"), new BigDecimal("12"), 60);
        BigDecimal obligationsAtLimit = new BigDecimal("10000").subtract(emi);
        ApplicationDraft atLimit = draft("50000", 60, "20000", obligationsAtLimit.toPlainString());
        Assessment passing = assess(atLimit, customer(LocalDate.of(1990, 1, 1)), PERSONAL);
        assertEquals(0, passing.foirPercentage().compareTo(new BigDecimal("50.0000")));
        assertTrue(passing.eligible());

        ApplicationDraft aboveLimit = draft("50000", 60, "20000",
                obligationsAtLimit.add(new BigDecimal("0.01")).toPlainString());
        assertFalse(assess(aboveLimit, customer(LocalDate.of(1990, 1, 1)), PERSONAL).eligible());
    }

    @Test
    void computesEmiUsingDecimalArithmetic() {
        assertEquals(0, service.calculateEmi(new BigDecimal("50000"), new BigDecimal("12"), 24)
                .compareTo(new BigDecimal("2353.67")));
    }

    private Assessment assess(ApplicationDraft draft, Customer customer, ProductRules rules) {
        return service.assess(customer, draft, rules, BUSINESS_DATE);
    }

    private static ApplicationDraft personalDraft() {
        return draft("50000", 12, "20000", "0");
    }

    private static ApplicationDraft draft(String amount, int tenure, String income, String obligations) {
        return new ApplicationDraft(1, LoanProduct.PERSONAL, null, null,
                new BigDecimal(amount), tenure, new BigDecimal(income), new BigDecimal(obligations));
    }

    private static Customer customer(LocalDate dateOfBirth) {
        return new Customer(1, "Test Customer", dateOfBirth, "0000000000", null, null);
    }

    private void assertContainsReason(ApplicationDraft draft, ProductRules rules, String expected) {
        Assessment result = assess(draft, customer(LocalDate.of(1990, 1, 1)), rules);
        assertFalse(result.eligible());
        assertTrue(result.reasons().stream().anyMatch(reason -> reason.contains(expected)),
                () -> "Expected reason containing '" + expected + "', got " + result.reasons());
    }
}

package com.newgen.los.service;

import com.newgen.los.config.BusinessClock;
import com.newgen.los.config.Database;
import com.newgen.los.config.LosConfiguration;
import com.newgen.los.dao.CustomerRepository;
import com.newgen.los.dao.LoanRepository;
import com.newgen.los.model.ApplicationDetails;
import com.newgen.los.model.ApplicationDraft;
import com.newgen.los.model.Assessment;
import com.newgen.los.model.Customer;
import com.newgen.los.model.LoanProduct;
import com.newgen.los.model.ProductRules;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Optional;

public final class LoanService {
    private final Database database;
    private final CustomerRepository customers;
    private final LoanRepository loans;
    private final EligibilityService eligibility;
    private final LosConfiguration configuration;
    private final BusinessClock clock;

    public LoanService(Database database, CustomerRepository customers, LoanRepository loans,
                       EligibilityService eligibility, LosConfiguration configuration, BusinessClock clock) {
        this.database = database;
        this.customers = customers;
        this.loans = loans;
        this.eligibility = eligibility;
        this.configuration = configuration;
        this.clock = clock;
    }

    public long createDraft(ApplicationDraft draft, String performedBy) throws Exception {
        validateDraft(draft);
        try {
            return loans.createDraft(draft, requiredActor(performedBy), clock.now());
        } catch (SQLException exception) {
            if (exception.getErrorCode() == 1062
                    && exception.getMessage() != null
                    && exception.getMessage().contains("uq_one_active_application")) {
                throw new IllegalArgumentException(
                        "This customer already has an active application for that product", exception);
            }
            throw exception;
        }
    }

    public void editDraft(long applicationId, ApplicationDraft draft, String performedBy) throws Exception {
        validateDraft(draft);
        loans.updateDraft(applicationId, draft, requiredActor(performedBy), clock.now());
    }

    public Assessment submit(long applicationId, String performedBy) throws Exception {
        String actor = requiredActor(performedBy);
        return database.inTransaction(connection -> {
            ApplicationDetails application = loans.findById(connection, applicationId, true)
                    .orElseThrow(() -> new IllegalArgumentException("Application not found"));
            if (!"DRAFT".equals(application.status())) {
                throw new IllegalStateException("Only a DRAFT application can be submitted");
            }
            Customer customer = customers.findById(connection, application.customerId())
                    .orElseThrow(() -> new SQLException("Customer not found for application"));
            LoanProduct product = LoanProduct.valueOf(application.product());
            ProductRules rules = configuration.rulesFor(product);
            ApplicationDraft draft = new ApplicationDraft(
                    application.customerId(), product, application.branchCode(), application.branchName(),
                    application.requestedAmount(), application.tenureMonths(), application.monthlyIncome(),
                    application.existingMonthlyObligations());
            Assessment result = eligibility.assess(customer, draft, rules, clock.today());
            String nextStatus = result.eligible() ? "UNDER_REVIEW" : "REJECTED";
            LocalDateTime submittedAt = clock.now();
            loans.saveAssessment(connection, applicationId, result, rules.annualInterestRate(),
                    nextStatus, jsonReasons(result.reasons()), submittedAt);
            String action = result.eligible() ? "SUBMISSION" : "ELIGIBILITY_REJECTION";
            String remarks = result.reasons().isEmpty() ? "Eligibility checks passed"
                    : String.join("; ", result.reasons());
            loans.insertHistory(connection, applicationId, action, "DRAFT", nextStatus,
                    actor, submittedAt, remarks);
            return result;
        });
    }

    public void review(long applicationId, boolean approve, String reviewerCode, String reason) throws Exception {
        validateReviewDecision(approve, reviewerCode, reason);
        database.inTransaction(connection -> {
            ApplicationDetails application = loans.findById(connection, applicationId, true)
                    .orElseThrow(() -> new IllegalArgumentException("Application not found"));
            if (!"UNDER_REVIEW".equals(application.status())) {
                throw new IllegalStateException("Only UNDER_REVIEW applications can be decided");
            }
            if (approve && !Boolean.TRUE.equals(application.eligible())) {
                throw new IllegalStateException("Only eligible applications can be approved");
            }
            String newStatus = approve ? "APPROVED" : "REJECTED";
            LocalDateTime decidedAt = clock.now();
            loans.saveDecision(connection, applicationId, newStatus, reviewerCode.trim(),
                    approve ? null : reason.trim(), decidedAt);
            loans.insertHistory(connection, applicationId,
                    approve ? "REVIEW_APPROVAL" : "REVIEW_REJECTION",
                    "UNDER_REVIEW", newStatus, reviewerCode.trim(), decidedAt,
                    approve ? "Application approved" : reason.trim());
            return null;
        });
    }

    public void disburse(long applicationId, String reference, String performedBy) throws Exception {
        if (reference == null || reference.isBlank()) {
            throw new IllegalArgumentException("Disbursement reference is required");
        }
        String actor = requiredActor(performedBy);
        database.inTransaction(connection -> {
            ApplicationDetails application = loans.findById(connection, applicationId, true)
                    .orElseThrow(() -> new IllegalArgumentException("Application not found"));
            if (!"APPROVED".equals(application.status())) {
                throw new IllegalStateException("Disbursement requires an APPROVED application");
            }
            LocalDateTime disbursedAt = clock.now();
            loans.insertDisbursement(connection, applicationId, reference.trim(),
                    application.requestedAmount(), disbursedAt);
            loans.updateStatus(connection, applicationId, "APPROVED", "DISBURSED");
            loans.insertHistory(connection, applicationId, "DISBURSEMENT",
                    "APPROVED", "DISBURSED", actor, disbursedAt,
                    "Full approved amount disbursed; reference " + reference.trim());
            return null;
        });
    }

    public Optional<ApplicationDetails> findApplication(long applicationId) throws SQLException {
        return loans.findById(applicationId);
    }

    public static String jsonReasons(java.util.List<String> reasons) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < reasons.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append('"').append(escapeJson(reasons.get(i))).append('"');
        }
        return json.append(']').toString();
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    private static void validateDraft(ApplicationDraft draft) {
        if (draft == null) {
            throw new IllegalArgumentException("Application details are required");
        }
        if (draft.customerId() <= 0) {
            throw new IllegalArgumentException("Select a valid customer");
        }
        if (draft.product() == null) {
            throw new IllegalArgumentException("Select a loan product");
        }
        if (draft.requestedAmount() == null || draft.requestedAmount().signum() <= 0) {
            throw new IllegalArgumentException("Requested amount must be positive");
        }
        if (draft.tenureMonths() <= 0) {
            throw new IllegalArgumentException("Tenure must be positive");
        }
        if (draft.monthlyIncome() == null || draft.monthlyIncome().signum() <= 0) {
            throw new IllegalArgumentException("Monthly income must be positive");
        }
        if (draft.existingMonthlyObligations() == null
                || draft.existingMonthlyObligations().signum() < 0) {
            throw new IllegalArgumentException("Existing obligations cannot be negative");
        }
    }

    private static String requiredActor(String actor) {
        if (actor == null || actor.isBlank()) {
            throw new IllegalArgumentException("Operator or reviewer name is required");
        }
        return actor.trim();
    }

    static void validateReviewDecision(boolean approve, String reviewerCode, String reason) {
        if (reviewerCode == null || reviewerCode.isBlank()) {
            throw new IllegalArgumentException("Reviewer code is required");
        }
        if (!approve && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A rejection reason is required");
        }
    }
}

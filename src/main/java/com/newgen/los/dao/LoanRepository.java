package com.newgen.los.dao;

import com.newgen.los.config.Database;
import com.newgen.los.model.ApplicationDetails;
import com.newgen.los.model.ApplicationDraft;
import com.newgen.los.model.ApplicationHistoryEntry;
import com.newgen.los.model.Assessment;
import com.newgen.los.model.Customer;
import com.newgen.los.model.PendingReview;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class LoanRepository {
    private final Database database;
    private final CustomerRepository customers;

    public LoanRepository(Database database, CustomerRepository customers) {
        this.database = database;
        this.customers = customers;
    }

    public long createDraft(ApplicationDraft draft, String performedBy, LocalDateTime createdAt) throws Exception {
        return database.inTransaction(connection -> {
            String applicationNumber = "LOS-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            String sql = """
                    INSERT INTO loan_application (
                        application_number, customer_id, product, branch_code, branch_name,
                        requested_amount, tenure_months, monthly_income, existing_monthly_obligations, status
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT')
                    """;
            long applicationId;
            try (PreparedStatement statement = connection.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, applicationNumber);
                statement.setLong(2, draft.customerId());
                statement.setString(3, draft.product().name());
                statement.setString(4, draft.branchCode());
                statement.setString(5, draft.branchName());
                statement.setBigDecimal(6, draft.requestedAmount());
                statement.setInt(7, draft.tenureMonths());
                statement.setBigDecimal(8, draft.monthlyIncome());
                statement.setBigDecimal(9, draft.existingMonthlyObligations());
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Application insert did not return an ID");
                    }
                    applicationId = keys.getLong(1);
                }
            }
            insertHistory(connection, applicationId, "APPLICATION_CREATED", null, "DRAFT",
                    performedBy, createdAt, "Application created");
            return applicationId;
        });
    }

    public void updateDraft(long applicationId, ApplicationDraft draft, String performedBy,
                            LocalDateTime performedAt) throws Exception {
        database.inTransaction(connection -> {
            String sql = """
                    UPDATE loan_application
                    SET product = ?, branch_code = ?, branch_name = ?, requested_amount = ?,
                        tenure_months = ?, monthly_income = ?, existing_monthly_obligations = ?
                    WHERE application_id = ? AND status = 'DRAFT'
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, draft.product().name());
                statement.setString(2, draft.branchCode());
                statement.setString(3, draft.branchName());
                statement.setBigDecimal(4, draft.requestedAmount());
                statement.setInt(5, draft.tenureMonths());
                statement.setBigDecimal(6, draft.monthlyIncome());
                statement.setBigDecimal(7, draft.existingMonthlyObligations());
                statement.setLong(8, applicationId);
                requireOneRow(statement.executeUpdate(), "Only a DRAFT application can be edited");
            }
            insertHistory(connection, applicationId, "DRAFT_EDITED", "DRAFT", "DRAFT",
                    performedBy, performedAt, "Draft application details updated");
            return null;
        });
    }

    public Optional<ApplicationDetails> findById(long applicationId) throws SQLException {
        try (Connection connection = database.openConnection()) {
            return findById(connection, applicationId, false);
        }
    }

    public Optional<ApplicationDetails> findById(Connection connection, long applicationId, boolean lock)
            throws SQLException {
        String sql = """
                SELECT la.application_id, la.application_number, la.customer_id, c.name AS customer_name,
                       c.date_of_birth, la.product, la.branch_code, la.branch_name, la.requested_amount,
                       la.tenure_months, la.monthly_income, la.existing_monthly_obligations,
                       la.annual_interest_rate, la.proposed_emi, la.foir_percentage, la.eligible,
                       la.status, la.submitted_at
                FROM loan_application la
                JOIN customer c ON c.customer_id = la.customer_id
                WHERE la.application_id = ?
                """ + (lock ? " FOR UPDATE" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, applicationId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? Optional.of(mapApplication(result)) : Optional.empty();
            }
        }
    }

    public List<ApplicationDetails> searchApplications(String searchText, int limit) throws SQLException {
        if (limit < 1 || limit > 200) {
            throw new IllegalArgumentException("Application search limit must be between 1 and 200");
        }
        String filter = searchText == null || searchText.isBlank() ? null : searchText.trim();
        String pattern = filter == null ? null : "%" + filter + "%";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT la.application_id, la.application_number, la.customer_id,
                            c.name AS customer_name, c.date_of_birth, la.product, la.branch_code,
                            la.branch_name, la.requested_amount, la.tenure_months, la.monthly_income,
                            la.existing_monthly_obligations, la.annual_interest_rate, la.proposed_emi,
                            la.foir_percentage, la.eligible, la.status, la.submitted_at
                     FROM loan_application la
                     JOIN customer c ON c.customer_id = la.customer_id
                     WHERE ? IS NULL
                        OR CAST(la.application_id AS CHAR) = ?
                        OR la.application_number LIKE ?
                        OR c.name LIKE ?
                        OR c.mobile = ?
                     ORDER BY la.created_at DESC, la.application_id DESC
                     LIMIT ?
                     """)) {
            statement.setString(1, filter);
            statement.setString(2, filter);
            statement.setString(3, pattern);
            statement.setString(4, pattern);
            statement.setString(5, filter);
            statement.setInt(6, limit);
            try (ResultSet result = statement.executeQuery()) {
                List<ApplicationDetails> applications = new ArrayList<>();
                while (result.next()) {
                    applications.add(mapApplication(result));
                }
                return applications;
            }
        }
    }

    public Optional<String> findEligibilityReasonsJson(long applicationId) throws SQLException {
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT eligibility_reasons FROM loan_application WHERE application_id = ?
                     """)) {
            statement.setLong(1, applicationId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? Optional.ofNullable(result.getString(1)) : Optional.empty();
            }
        }
    }

    public void saveAssessment(Connection connection, long applicationId, Assessment assessment,
                               java.math.BigDecimal annualRate, String newStatus, String reasonsJson,
                               LocalDateTime submittedAt) throws SQLException {
        String sql = """
                UPDATE loan_application
                SET annual_interest_rate = ?, proposed_emi = ?, foir_percentage = ?, eligible = ?,
                    eligibility_reasons = ?, submitted_at = ?, status = ?
                WHERE application_id = ? AND status = 'DRAFT'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBigDecimal(1, annualRate);
            setNullableDecimal(statement, 2, assessment.emi());
            setNullableDecimal(statement, 3, assessment.foirPercentage());
            statement.setBoolean(4, assessment.eligible());
            statement.setString(5, reasonsJson);
            statement.setTimestamp(6, Timestamp.valueOf(submittedAt));
            statement.setString(7, newStatus);
            statement.setLong(8, applicationId);
            requireOneRow(statement.executeUpdate(), "Application is no longer in DRAFT");
        }
    }

    public void saveDecision(Connection connection, long applicationId, String status,
                             String reviewerCode, String reason, LocalDateTime decidedAt) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE loan_application
                SET status = ?, reviewer_code = ?, decision_reason = ?, decided_at = ?
                WHERE application_id = ? AND status = 'UNDER_REVIEW'
                """)) {
            statement.setString(1, status);
            statement.setString(2, reviewerCode);
            statement.setString(3, reason);
            statement.setTimestamp(4, Timestamp.valueOf(decidedAt));
            statement.setLong(5, applicationId);
            requireOneRow(statement.executeUpdate(), "Application is no longer UNDER_REVIEW");
        }
    }

    public void updateStatus(Connection connection, long applicationId, String expectedStatus,
                            String newStatus) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE loan_application SET status = ?
                WHERE application_id = ? AND status = ?
                """)) {
            statement.setString(1, newStatus);
            statement.setLong(2, applicationId);
            statement.setString(3, expectedStatus);
            requireOneRow(statement.executeUpdate(), "Expected application status " + expectedStatus);
        }
    }

    public void insertDisbursement(Connection connection, long applicationId, String reference,
                                   java.math.BigDecimal amount, LocalDateTime disbursedAt) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO disbursement (application_id, reference, amount, disbursed_at)
                VALUES (?, ?, ?, ?)
                """)) {
            statement.setLong(1, applicationId);
            statement.setString(2, reference);
            statement.setBigDecimal(3, amount);
            statement.setTimestamp(4, Timestamp.valueOf(disbursedAt));
            statement.executeUpdate();
        }
    }

    public List<Long> findUnpushedDisbursedApplications(Connection connection, long afterId, int limit)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT la.application_id
                FROM loan_application la
                LEFT JOIN ng_core_banking cb ON cb.application_id = la.application_id
                WHERE la.status = 'DISBURSED' AND cb.application_id IS NULL
                  AND la.application_id > ?
                ORDER BY la.application_id
                LIMIT ?
                """)) {
            statement.setLong(1, afterId);
            statement.setInt(2, limit);
            try (ResultSet result = statement.executeQuery()) {
                List<Long> applicationIds = new ArrayList<>();
                while (result.next()) {
                    applicationIds.add(result.getLong(1));
                }
                return applicationIds;
            }
        }
    }

    public List<PendingReview> findPendingReviews() throws SQLException {
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT la.application_id, la.application_number, c.name AS customer_name,
                            la.requested_amount, la.submitted_at
                     FROM loan_application la
                     JOIN customer c ON c.customer_id = la.customer_id
                     WHERE la.status = 'UNDER_REVIEW'
                     ORDER BY la.submitted_at, la.application_id
                     """);
             ResultSet result = statement.executeQuery()) {
            List<PendingReview> applications = new ArrayList<>();
            while (result.next()) {
                Timestamp submittedAt = result.getTimestamp("submitted_at");
                applications.add(new PendingReview(
                        result.getLong("application_id"),
                        result.getString("application_number"),
                        result.getString("customer_name"),
                        result.getBigDecimal("requested_amount"),
                        submittedAt == null ? null : submittedAt.toLocalDateTime()));
            }
            return applications;
        }
    }

    public List<ApplicationHistoryEntry> findHistory(long applicationId) throws SQLException {
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT action, old_status, new_status, performed_by, performed_at, remarks
                     FROM application_history
                     WHERE application_id = ?
                     ORDER BY performed_at, history_id
                     """)) {
            statement.setLong(1, applicationId);
            try (ResultSet result = statement.executeQuery()) {
                List<ApplicationHistoryEntry> history = new ArrayList<>();
                while (result.next()) {
                    Timestamp performedAt = result.getTimestamp("performed_at");
                    history.add(new ApplicationHistoryEntry(
                            result.getString("action"),
                            result.getString("old_status"),
                            result.getString("new_status"),
                            result.getString("performed_by"),
                            performedAt == null ? null : performedAt.toLocalDateTime(),
                            result.getString("remarks")));
                }
                return history;
            }
        }
    }

    public boolean pushToCore(Connection connection, ApplicationDetails application,
                              LocalDateTime pushedAt, String performedBy) throws SQLException {
        Optional<Customer> customer = customers.findById(connection, application.customerId());
        if (customer.isEmpty()) {
            throw new SQLException("Customer missing for application " + application.applicationNumber());
        }
        String sql = """
                INSERT INTO ng_core_banking (
                    customer_id, application_id, customer_name, address, date_of_birth, kyc_details,
                    approved_amount, disbursed_amount, disbursed_date
                )
                SELECT c.customer_id, la.application_id, c.name, c.address, c.date_of_birth, c.kyc_details,
                       la.requested_amount, d.amount, d.disbursed_at
                FROM loan_application la
                JOIN customer c ON c.customer_id = la.customer_id
                JOIN disbursement d ON d.application_id = la.application_id
                WHERE la.application_id = ? AND la.status = 'DISBURSED'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, application.applicationId());
            if (statement.executeUpdate() == 0) {
                return false;
            }
        }
        updateStatus(connection, application.applicationId(), "DISBURSED", "EXIT");
        insertHistory(connection, application.applicationId(), "CORE_BANKING_PUSH",
                "DISBURSED", "EXIT", performedBy, pushedAt, "Core banking row created");
        return true;
    }

    public void insertHistory(Connection connection, long applicationId, String action,
                              String oldStatus, String newStatus, String performedBy,
                              LocalDateTime performedAt, String remarks) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO application_history (
                    application_id, action, old_status, new_status, performed_by, performed_at, remarks
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """)) {
            statement.setLong(1, applicationId);
            statement.setString(2, action);
            if (oldStatus == null) {
                statement.setNull(3, Types.VARCHAR);
            } else {
                statement.setString(3, oldStatus);
            }
            statement.setString(4, newStatus);
            statement.setString(5, performedBy);
            statement.setTimestamp(6, Timestamp.valueOf(performedAt));
            statement.setString(7, remarks);
            statement.executeUpdate();
        }
    }

    private ApplicationDetails mapApplication(ResultSet result) throws SQLException {
        Date dob = result.getDate("date_of_birth");
        Timestamp submittedAt = result.getTimestamp("submitted_at");
        boolean eligibleValue = result.getBoolean("eligible");
        Boolean eligible = result.wasNull() ? null : eligibleValue;
        return new ApplicationDetails(
                result.getLong("application_id"),
                result.getString("application_number"),
                result.getLong("customer_id"),
                result.getString("customer_name"),
                dob.toLocalDate(),
                result.getString("product"),
                result.getString("branch_code"),
                result.getString("branch_name"),
                result.getBigDecimal("requested_amount"),
                result.getInt("tenure_months"),
                result.getBigDecimal("monthly_income"),
                result.getBigDecimal("existing_monthly_obligations"),
                result.getBigDecimal("annual_interest_rate"),
                result.getBigDecimal("proposed_emi"),
                result.getBigDecimal("foir_percentage"),
                eligible,
                result.getString("status"),
                submittedAt == null ? null : submittedAt.toLocalDateTime());
    }

    private static void setNullableDecimal(PreparedStatement statement, int index,
                                           java.math.BigDecimal value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.DECIMAL);
        } else {
            statement.setBigDecimal(index, value);
        }
    }

    private static void requireOneRow(int changedRows, String message) throws SQLException {
        if (changedRows != 1) {
            throw new SQLException(message);
        }
    }
}

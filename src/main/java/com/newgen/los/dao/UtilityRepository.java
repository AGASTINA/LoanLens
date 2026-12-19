package com.newgen.los.dao;

import com.newgen.los.config.Database;
import com.newgen.los.model.PendingApplication;
import com.newgen.los.service.OverdueUtilityService;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class UtilityRepository {
    private final Database database;

    public UtilityRepository(Database database) {
        this.database = database;
    }

    public long startRun(LocalDateTime startedAt) throws Exception {
        return database.inTransaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO utility_run (started_at, result) VALUES (?, 'RUNNING')",
                    PreparedStatement.RETURN_GENERATED_KEYS)) {
                statement.setTimestamp(1, Timestamp.valueOf(startedAt));
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Utility run insert did not return an ID");
                    }
                    return keys.getLong(1);
                }
            }
        });
    }

    public List<PendingApplication> findPendingApplications(LocalDate businessDate) throws SQLException {
        String sql = """
                SELECT la.application_id, la.application_number, c.name AS customer_name,
                       c.mobile, la.product, la.branch_code, la.requested_amount, la.submitted_at,
                       DATEDIFF(?, DATE(la.submitted_at)) AS days_waiting
                FROM loan_application la
                JOIN customer c ON c.customer_id = la.customer_id
                WHERE la.status = 'UNDER_REVIEW' AND la.submitted_at IS NOT NULL
                ORDER BY la.submitted_at, la.application_id
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setDate(1, java.sql.Date.valueOf(businessDate));
            try (ResultSet result = statement.executeQuery()) {
                List<PendingApplication> applications = new ArrayList<>();
                while (result.next()) {
                    long daysWaiting = result.getLong("days_waiting");
                    applications.add(new PendingApplication(
                            result.getLong("application_id"),
                            result.getString("application_number"),
                            result.getString("customer_name"),
                            result.getString("mobile"),
                            result.getString("product"),
                            result.getString("branch_code"),
                            result.getBigDecimal("requested_amount"),
                            result.getTimestamp("submitted_at").toLocalDateTime(),
                            daysWaiting,
                            OverdueUtilityService.isOverdue(daysWaiting)));
                }
                return applications;
            }
        }
    }

    public List<Map<String, Object>> recentRuns() throws SQLException {
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT run_id, started_at, completed_at, result, applications_processed,
                            alerts_created, error_message
                     FROM utility_run
                     ORDER BY run_id DESC
                     LIMIT 10
                     """);
             ResultSet result = statement.executeQuery()) {
            List<Map<String, Object>> runs = new ArrayList<>();
            while (result.next()) {
                Map<String, Object> run = new LinkedHashMap<>();
                run.put("runId", result.getLong("run_id"));
                Timestamp started = result.getTimestamp("started_at");
                Timestamp completed = result.getTimestamp("completed_at");
                run.put("startedAt", started == null ? null : started.toLocalDateTime().toString());
                run.put("completedAt", completed == null ? null : completed.toLocalDateTime().toString());
                run.put("result", result.getString("result"));
                run.put("applicationsProcessed", result.getInt("applications_processed"));
                run.put("alertsCreated", result.getInt("alerts_created"));
                run.put("errorMessage", result.getString("error_message"));
                runs.add(run);
            }
            return runs;
        }
    }

    public int insertOverdueAlerts(Connection connection, List<Long> applicationIds,
                                   LocalDateTime createdAt) throws SQLException {
        int created = 0;
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT IGNORE INTO system_alert (application_id, alert_type, created_at)
                VALUES (?, 'OVERDUE_REVIEW', ?)
                """)) {
            for (long applicationId : applicationIds) {
                statement.setLong(1, applicationId);
                statement.setTimestamp(2, Timestamp.valueOf(createdAt));
                created += statement.executeUpdate();
            }
        }
        return created;
    }

    public void completeRun(Connection connection, long runId, LocalDateTime completedAt,
                            int applicationsProcessed, int alertsCreated) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE utility_run
                SET completed_at = ?, result = 'SUCCESS', applications_processed = ?,
                    alerts_created = ?, error_message = NULL
                WHERE run_id = ? AND result = 'RUNNING'
                """)) {
            statement.setTimestamp(1, Timestamp.valueOf(completedAt));
            statement.setInt(2, applicationsProcessed);
            statement.setInt(3, alertsCreated);
            statement.setLong(4, runId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("Could not complete utility run " + runId);
            }
        }
    }

    public void failRun(Connection connection, long runId, LocalDateTime completedAt,
                        String errorMessage) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE utility_run
                SET completed_at = ?, result = 'FAILED', error_message = ?
                WHERE run_id = ?
                """)) {
            statement.setTimestamp(1, Timestamp.valueOf(completedAt));
            if (errorMessage == null || errorMessage.isBlank()) {
                statement.setNull(2, Types.VARCHAR);
            } else {
                statement.setString(2, errorMessage);
            }
            statement.setLong(3, runId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("Could not record failure for utility run " + runId);
            }
        }
    }
}

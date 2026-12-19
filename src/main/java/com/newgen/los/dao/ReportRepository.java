package com.newgen.los.dao;

import com.newgen.los.config.Database;
import com.newgen.los.model.ReportData;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class ReportRepository {
    private final Database database;

    public ReportRepository(Database database) {
        this.database = database;
    }

    public ReportData applicationRegister(String product, String status) throws SQLException {
        String sql = """
                SELECT la.application_number, c.name AS customer_name, la.product, la.requested_amount,
                       la.proposed_emi, la.status, la.submitted_at
                FROM loan_application la
                JOIN customer c ON c.customer_id = la.customer_id
                WHERE (? IS NULL OR la.product = ?)
                  AND (? IS NULL OR la.status = ?)
                ORDER BY la.created_at DESC, la.application_id DESC
                """;
        return query(sql, statement -> {
            setNullableString(statement, 1, product);
            setNullableString(statement, 2, product);
            setNullableString(statement, 3, status);
            setNullableString(statement, 4, status);
        });
    }

    public ReportData productPipeline() throws SQLException {
        return query("""
                SELECT product, status, COUNT(*) AS application_count,
                       SUM(requested_amount) AS total_requested_amount
                FROM loan_application
                GROUP BY product, status
                ORDER BY product, status
                """, statement -> {
        });
    }

    public ReportData branchProductPipeline() throws SQLException {
        return query("""
                SELECT COALESCE(branch_code, 'UNASSIGNED') AS branch_code,
                       COALESCE(branch_name, 'Unassigned') AS branch_name,
                       product, COUNT(*) AS application_count,
                       SUM(requested_amount) AS total_requested_amount
                FROM loan_application
                GROUP BY COALESCE(branch_code, 'UNASSIGNED'),
                         COALESCE(branch_name, 'Unassigned'), product
                ORDER BY branch_code, product
                """, statement -> {
        });
    }

    public ReportData disbursements(LocalDate startDate, LocalDate endDate, Period period) throws SQLException {
        return disbursements(startDate, endDate, period, null);
    }

    public ReportData disbursements(LocalDate startDate, LocalDate endDate, Period period,
                                    String branchCode) throws SQLException {
        String periodColumns;
        String groupBy;
        switch (period) {
            case DAILY -> {
                periodColumns = "DATE(d.disbursed_at) AS disbursement_date,";
                groupBy = "DATE(d.disbursed_at),";
            }
            case MONTHLY -> {
                periodColumns = "YEAR(d.disbursed_at) AS disbursement_year, "
                        + "MONTH(d.disbursed_at) AS disbursement_month,";
                groupBy = "YEAR(d.disbursed_at), MONTH(d.disbursed_at),";
            }
            case QUARTERLY -> {
                periodColumns = "YEAR(d.disbursed_at) AS disbursement_year, "
                        + "QUARTER(d.disbursed_at) AS disbursement_quarter,";
                groupBy = "YEAR(d.disbursed_at), QUARTER(d.disbursed_at),";
            }
            default -> throw new IllegalArgumentException("Unsupported disbursement period");
        }
        String sql = """
                SELECT %s COALESCE(la.branch_code, 'UNASSIGNED') AS branch_code,
                       COALESCE(la.branch_name, 'Unassigned') AS branch_name,
                       COUNT(*) AS disbursement_count, SUM(d.amount) AS total_disbursed_amount
                FROM disbursement d
                JOIN loan_application la ON la.application_id = d.application_id
                WHERE d.disbursed_at >= ?
                  AND d.disbursed_at < DATE_ADD(?, INTERVAL 1 DAY)
                  AND (? IS NULL OR la.branch_code = ?)
                GROUP BY %s COALESCE(la.branch_code, 'UNASSIGNED'),
                         COALESCE(la.branch_name, 'Unassigned')
                ORDER BY 1, branch_code
                """.formatted(periodColumns, groupBy);
        return query(sql, statement -> {
            statement.setDate(1, Date.valueOf(startDate));
            statement.setDate(2, Date.valueOf(endDate));
            setNullableString(statement, 3, branchCode);
            setNullableString(statement, 4, branchCode);
        });
    }

    public ReportData overdueReviews(LocalDate businessDate) throws SQLException {
        return query("""
                SELECT la.application_number, c.name AS customer_name, la.requested_amount,
                       DATEDIFF(?, DATE(la.submitted_at)) AS days_waiting
                FROM loan_application la
                JOIN customer c ON c.customer_id = la.customer_id
                WHERE la.status = 'UNDER_REVIEW'
                  AND la.submitted_at IS NOT NULL
                  AND DATEDIFF(?, DATE(la.submitted_at)) > 2
                ORDER BY la.submitted_at, la.application_id
                """, statement -> {
            statement.setDate(1, Date.valueOf(businessDate));
            statement.setDate(2, Date.valueOf(businessDate));
        });
    }

    public ReportData customersWithoutDisbursement() throws SQLException {
        return query("""
                SELECT c.customer_id, c.name AS customer_name, c.mobile
                FROM customer c
                WHERE EXISTS (
                    SELECT 1 FROM loan_application la WHERE la.customer_id = c.customer_id
                )
                AND NOT EXISTS (
                    SELECT 1
                    FROM loan_application la
                    JOIN disbursement d ON d.application_id = la.application_id
                    WHERE la.customer_id = c.customer_id
                )
                ORDER BY c.customer_id
                """, statement -> {
        });
    }

    public ReportData repeatApplicants() throws SQLException {
        return query("""
                SELECT c.customer_id, c.name AS customer_name,
                       COUNT(la.application_id) AS application_count,
                       SUM(la.requested_amount) AS total_requested_amount
                FROM customer c
                JOIN loan_application la ON la.customer_id = c.customer_id
                GROUP BY c.customer_id, c.name
                HAVING COUNT(la.application_id) > 1
                ORDER BY application_count DESC, c.customer_id
                """, statement -> {
        });
    }

    private ReportData query(String sql, StatementBinder binder) throws SQLException {
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            try (ResultSet result = statement.executeQuery()) {
                ResultSetMetaData metadata = result.getMetaData();
                List<String> headers = new ArrayList<>();
                for (int i = 1; i <= metadata.getColumnCount(); i++) {
                    headers.add(metadata.getColumnLabel(i));
                }
                List<List<String>> rows = new ArrayList<>();
                while (result.next()) {
                    List<String> row = new ArrayList<>();
                    for (int i = 1; i <= metadata.getColumnCount(); i++) {
                        Object value = result.getObject(i);
                        row.add(value == null ? "" : value.toString());
                    }
                    rows.add(row);
                }
                return new ReportData(List.copyOf(headers), List.copyOf(rows));
            }
        }
    }

    private static void setNullableString(PreparedStatement statement, int index, String value) throws SQLException {
        if (value == null || value.isBlank()) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, value);
        }
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }

    public enum Period {
        DAILY,
        MONTHLY,
        QUARTERLY
    }
}

package com.newgen.los.service;

import com.newgen.los.config.LosConfiguration;
import com.newgen.los.dao.ReportRepository;
import com.newgen.los.dao.ReportRepository.Period;
import com.newgen.los.model.LoanProduct;
import com.newgen.los.model.ReportData;
import com.newgen.los.util.CsvExporter;

import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;

public final class ReportService {
    private static final Set<String> STATUSES = Set.of(
            "DRAFT", "UNDER_REVIEW", "APPROVED", "REJECTED", "DISBURSED", "EXIT");

    private final ReportRepository reports;
    private final CsvExporter csvExporter;
    private final Path outputDirectory;

    public ReportService(ReportRepository reports, LosConfiguration configuration, CsvExporter csvExporter) {
        this(reports, Path.of(configuration.outputDirectory()).resolve("reports"), csvExporter);
    }

    public ReportService(ReportRepository reports, Path outputDirectory, CsvExporter csvExporter) {
        this.reports = reports;
        this.csvExporter = csvExporter;
        this.outputDirectory = outputDirectory;
    }

    public ReportData applicationRegister(String product, String status) throws SQLException {
        String normalizedProduct = product == null || product.isBlank()
                ? null : LoanProduct.valueOf(product.trim().toUpperCase(Locale.ROOT)).name();
        String normalizedStatus = status == null || status.isBlank()
                ? null : status.trim().toUpperCase(Locale.ROOT);
        if (normalizedStatus != null && !STATUSES.contains(normalizedStatus)) {
            throw new IllegalArgumentException("Unknown application status: " + status);
        }
        return reports.applicationRegister(normalizedProduct, normalizedStatus);
    }

    public ReportData productPipeline() throws SQLException {
        return reports.productPipeline();
    }

    public ReportData branchProductPipeline() throws SQLException {
        return reports.branchProductPipeline();
    }

    public ReportData disbursements(LocalDate startDate, LocalDate endDate, Period period,
                                    String branchCode) throws SQLException {
        if (startDate == null || endDate == null || startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("Start date must be on or before end date");
        }
        return reports.disbursements(startDate, endDate, period,
                branchCode == null || branchCode.isBlank() ? null : branchCode.trim());
    }

    public ReportData overdueReviews(LocalDate businessDate) throws SQLException {
        return reports.overdueReviews(businessDate);
    }

    public ReportData customersWithoutDisbursement() throws SQLException {
        return reports.customersWithoutDisbursement();
    }

    public ReportData repeatApplicants() throws SQLException {
        return reports.repeatApplicants();
    }

    public Path export(String reportName, ReportData data) throws java.io.IOException {
        return csvExporter.writeReport(outputDirectory, reportName, data);
    }
}

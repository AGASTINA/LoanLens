package com.newgen.los.util;

import com.newgen.los.model.PendingApplication;
import com.newgen.los.model.ReportData;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public final class CsvExporter {
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    public Path writeReport(Path outputDirectory, String reportName, ReportData report) throws IOException {
        Files.createDirectories(outputDirectory);
        String safeName = reportName.toLowerCase().replaceAll("[^a-z0-9]+", "_");
        Path path = outputDirectory.resolve(safeName + "_" + LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".csv");
        List<String> lines = new ArrayList<>();
        lines.add(row(report.headers()));
        for (List<String> values : report.rows()) {
            lines.add(row(values));
        }
        Files.write(path, lines, StandardCharsets.UTF_8);
        return path;
    }

    public Path writePendingApplications(Path outputDirectory, LocalDate businessDate,
                                         List<PendingApplication> applications) throws IOException {
        Files.createDirectories(outputDirectory);
        Path path = outputDirectory.resolve("pending_applications_" + businessDate.format(FILE_DATE) + ".csv");
        List<String> lines = new ArrayList<>();
        lines.add(row(List.of("ApplicationNumber", "CustomerName", "Mobile", "Product", "BranchCode",
                "RequestedAmount", "SubmittedAt", "DaysWaiting", "OverdueFlag")));
        for (PendingApplication application : applications) {
            lines.add(row(List.of(
                    application.applicationNumber(),
                    application.customerName(),
                    application.mobile(),
                    application.product(),
                    nullToEmpty(application.branchCode()),
                    application.requestedAmount().toPlainString(),
                    application.submittedAt().toString(),
                    Long.toString(application.daysWaiting()),
                    application.overdue() ? "Y" : "N")));
        }
        Files.write(path, lines, StandardCharsets.UTF_8);
        return path;
    }

    private static String row(List<String> cells) {
        return cells.stream().map(CsvExporter::escape).reduce((a, b) -> a + "," + b).orElse("");
    }

    private static String escape(String value) {
        String safe = nullToEmpty(value);
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}

package com.newgen.los.util;

import com.newgen.los.model.PendingApplication;
import com.newgen.los.model.ReportData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvExporterTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void exportsReportValuesWithCsvEscaping() throws Exception {
        CsvExporter exporter = new CsvExporter();
        Path csv = exporter.writeReport(temporaryDirectory, "test",
                new ReportData(List.of("customer_name", "amount"),
                        List.of(List.of("Doe, \"Jane\"", "1200.50"))));

        String text = Files.readString(csv);
        assertTrue(text.contains("\"customer_name\",\"amount\""));
        assertTrue(text.contains("\"Doe, \"\"Jane\"\"\",\"1200.50\""));
    }

    @Test
    void dailyPendingExportIncludesOverdueFlag() throws Exception {
        CsvExporter exporter = new CsvExporter();
        PendingApplication pending = new PendingApplication(
                7, "LOS-7", "Test Customer", "0000000000", "PERSONAL", "B01",
                new BigDecimal("100000"), LocalDateTime.of(2026, 12, 19, 9, 0), 3, true);

        Path csv = exporter.writePendingApplications(temporaryDirectory,
                LocalDate.of(2026, 12, 19), List.of(pending));

        String text = Files.readString(csv);
        assertTrue(text.contains("\"OverdueFlag\""));
        assertTrue(text.contains("\"3\",\"Y\""));
    }
}

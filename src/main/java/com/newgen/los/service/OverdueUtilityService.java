package com.newgen.los.service;

import com.newgen.los.config.BusinessClock;
import com.newgen.los.config.Database;
import com.newgen.los.dao.UtilityRepository;
import com.newgen.los.model.OverdueRunResult;
import com.newgen.los.model.PendingApplication;
import com.newgen.los.util.CsvExporter;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.sql.SQLException;

public final class OverdueUtilityService {
    private final Database database;
    private final UtilityRepository utilities;
    private final BusinessClock clock;
    private final Path outputDirectory;
    private final CsvExporter csvExporter;

    public OverdueUtilityService(Database database, UtilityRepository utilities, BusinessClock clock,
                                 Path outputDirectory, CsvExporter csvExporter) {
        this.database = database;
        this.utilities = utilities;
        this.clock = clock;
        this.outputDirectory = outputDirectory;
        this.csvExporter = csvExporter;
    }

    public OverdueRunResult runNow() throws Exception {
        LocalDateTime startedAt = clock.now();
        long runId = utilities.startRun(startedAt);
        try {
            List<PendingApplication> pending = utilities.findPendingApplications(clock.today());
            Path csvPath = csvExporter.writePendingApplications(outputDirectory, clock.today(), pending);
            List<Long> overdueIds = pending.stream()
                    .filter(application -> isOverdue(application.daysWaiting()))
                    .map(PendingApplication::applicationId)
                    .toList();
            int alertsCreated = database.inTransaction(connection -> {
                int inserted = utilities.insertOverdueAlerts(connection, overdueIds, clock.now());
                utilities.completeRun(connection, runId, clock.now(), pending.size(), inserted);
                return inserted;
            });
            return new OverdueRunResult(runId, pending.size(), alertsCreated, csvPath);
        } catch (Exception exception) {
            try {
                database.inTransaction(connection -> {
                    utilities.failRun(connection, runId, clock.now(), exception.toString());
                    return null;
                });
            } catch (Exception recordFailure) {
                exception.addSuppressed(recordFailure);
            }
            throw exception;
        }
    }

    public List<Map<String, Object>> recentRuns() throws SQLException {
        return utilities.recentRuns();
    }

    public static boolean isOverdue(long daysWaiting) {
        return daysWaiting > 2;
    }
}

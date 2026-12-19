package com.newgen.los.service;

import com.newgen.los.config.BusinessClock;
import com.newgen.los.config.Database;
import com.newgen.los.dao.LoanRepository;
import com.newgen.los.model.ApplicationDetails;
import com.newgen.los.model.CorePushResult;

import java.sql.Connection;
import java.util.List;
import java.util.Optional;

public final class CoreDataPushService {
    private static final int BATCH_SIZE = 200;

    private final Database database;
    private final LoanRepository loans;
    private final BusinessClock clock;

    public CoreDataPushService(Database database, LoanRepository loans, BusinessClock clock) {
        this.database = database;
        this.loans = loans;
        this.clock = clock;
    }

    public CorePushResult processPending() throws Exception {
        int pushed = 0;
        int failures = 0;
        long afterId = 0;
        while (true) {
            List<Long> candidates;
            try (Connection connection = database.openConnection()) {
                candidates = loans.findUnpushedDisbursedApplications(connection, afterId, BATCH_SIZE);
            }
            if (candidates.isEmpty()) {
                break;
            }
            for (long applicationId : candidates) {
                afterId = applicationId;
                try {
                    boolean completed = database.inTransaction(connection -> pushOne(connection, applicationId));
                    if (completed) {
                        pushed++;
                    }
                } catch (Exception exception) {
                    failures++;
                    System.err.println("CoreDataPush failed for application " + applicationId
                            + ": " + exception.getMessage());
                }
            }
        }
        return new CorePushResult(pushed, failures);
    }

    private boolean pushOne(Connection connection, long applicationId) throws Exception {
        Optional<ApplicationDetails> application = loans.findById(connection, applicationId, true);
        if (application.isEmpty() || !"DISBURSED".equals(application.get().status())) {
            return false;
        }
        return loans.pushToCore(connection, application.get(), clock.now(), "CoreDataPush");
    }
}

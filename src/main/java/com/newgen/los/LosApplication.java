package com.newgen.los;

import com.newgen.los.config.BusinessClock;
import com.newgen.los.config.Database;
import com.newgen.los.config.LosConfiguration;
import com.newgen.los.console.ConsoleApplication;
import com.newgen.los.dao.CustomerRepository;
import com.newgen.los.dao.LoanRepository;
import com.newgen.los.dao.ReportRepository;
import com.newgen.los.dao.UtilityRepository;
import com.newgen.los.service.ApplicationFormService;
import com.newgen.los.service.CoreDataPushService;
import com.newgen.los.service.CustomerService;
import com.newgen.los.service.EligibilityService;
import com.newgen.los.service.LoanService;
import com.newgen.los.service.OverdueUtilityService;
import com.newgen.los.service.ReportService;
import com.newgen.los.util.CsvExporter;
import com.newgen.los.web.LoanLensHttpServer;

import java.sql.Connection;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Scanner;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class LosApplication {
    private LosApplication() {
    }

    public static void main(String[] args) {
        try {
            runApplication(args);
        } catch (Exception exception) {
            System.err.println("Could not start Newgen Mini LOS: " + exception.getMessage());
            System.exit(1);
        }
    }

    private static void runApplication(String[] args) throws Exception {
        LosConfiguration configuration = new LosConfiguration();
        Database database = new Database(configuration);
        try (Connection ignored = database.openConnection()) {
            System.out.println("Connected to the configured loan database.");
        }

        BusinessClock clock = new BusinessClock(configuration.hasBusinessDateOverride()
                ? configuration.businessDate() : null, configuration.loanLensDemoMode());
        CustomerRepository customerRepository = new CustomerRepository(database);
        LoanRepository loanRepository = new LoanRepository(database, customerRepository);
        ReportRepository reportRepository = new ReportRepository(database);
        UtilityRepository utilityRepository = new UtilityRepository(database);
        CsvExporter csvExporter = new CsvExporter();

        CustomerService customerService = new CustomerService(customerRepository);
        LoanService loanService = new LoanService(database, customerRepository, loanRepository,
                new EligibilityService(), configuration, clock);
        ReportService reportService = new ReportService(reportRepository, configuration, csvExporter);
        OverdueUtilityService overdueUtility = new OverdueUtilityService(
                database, utilityRepository, clock,
                java.nio.file.Path.of(configuration.outputDirectory()), csvExporter);
        CoreDataPushService coreDataPush = new CoreDataPushService(database, loanRepository, clock);
        ApplicationFormService formService = new ApplicationFormService(
                loanRepository, customerRepository, configuration);

        long pollSeconds = configuration.corePushPollSeconds();
        if (pollSeconds <= 0) {
            throw new IllegalArgumentException("Core Data Push polling interval must be greater than zero");
        }
        ScheduledExecutorService background = Executors.newScheduledThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "los-background-utility");
            thread.setDaemon(true);
            return thread;
        });
        scheduleCorePush(background, coreDataPush, pollSeconds);
        scheduleDailyOverdueUtility(background, overdueUtility, configuration);

        try {
            if (List.of(args).contains("--web")) {
                int port = Integer.parseInt(System.getenv().getOrDefault("LOANLENS_PORT", "8080"));
                LoanLensHttpServer server = new LoanLensHttpServer(new LoanLensHttpServer.Services(
                        customerRepository, loanRepository, customerService, loanService,
                        new EligibilityService(), configuration, reportService, overdueUtility,
                        coreDataPush, formService, clock), port);
                Runtime.getRuntime().addShutdownHook(new Thread(server::close, "loanlens-shutdown"));
                server.start();
                System.out.println("LoanLens is available at http://localhost:" + port);
                server.await();
            } else {
                new ConsoleApplication(new Scanner(System.in), customerService, loanService, loanRepository,
                        reportService, overdueUtility, coreDataPush, formService, clock).run();
            }
        } finally {
            background.shutdown();
            if (!background.awaitTermination(10, TimeUnit.SECONDS)) {
                background.shutdownNow();
            }
        }
    }

    private static void scheduleCorePush(ScheduledExecutorService scheduler,
                                         CoreDataPushService coreDataPush, long pollSeconds) {
        scheduler.scheduleWithFixedDelay(() -> {
            try {
                var result = coreDataPush.processPending();
                if (result.pushed() > 0 || result.failures() > 0) {
                    System.out.println("Background CoreDataPush: " + result.pushed()
                            + " pushed, " + result.failures() + " failed.");
                }
            } catch (Exception exception) {
                System.err.println("Background CoreDataPush failed: " + exception.getMessage());
            }
        }, 0, pollSeconds, TimeUnit.SECONDS);
    }

    private static void scheduleDailyOverdueUtility(ScheduledExecutorService scheduler,
                                                    OverdueUtilityService overdueUtility,
                                                    LosConfiguration configuration) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime nextRun = now.with(configuration.dailyUtilityTime());
        if (!nextRun.isAfter(now)) {
            nextRun = nextRun.plusDays(1);
        }
        long initialDelayMillis = Duration.between(now, nextRun).toMillis();
        scheduler.scheduleAtFixedRate(() -> {
            try {
                var result = overdueUtility.runNow();
                System.out.println("Daily overdue utility completed. Run " + result.runId()
                        + ", alerts created " + result.alertsCreated()
                        + ", CSV " + result.csvPath());
            } catch (Exception exception) {
                System.err.println("Daily overdue utility failed: " + exception.getMessage());
            }
        }, initialDelayMillis, TimeUnit.DAYS.toMillis(1), TimeUnit.MILLISECONDS);
    }
}

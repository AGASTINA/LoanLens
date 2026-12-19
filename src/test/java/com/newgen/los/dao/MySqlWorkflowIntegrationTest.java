package com.newgen.los.dao;

import com.newgen.los.config.BusinessClock;
import com.newgen.los.config.Database;
import com.newgen.los.config.LosConfiguration;
import com.newgen.los.dao.ReportRepository.Period;
import com.newgen.los.model.ApplicationDraft;
import com.newgen.los.model.Assessment;
import com.newgen.los.model.CorePushResult;
import com.newgen.los.model.Customer;
import com.newgen.los.model.LoanProduct;
import com.newgen.los.model.OverdueRunResult;
import com.newgen.los.service.ApplicationFormService;
import com.newgen.los.service.CoreDataPushService;
import com.newgen.los.service.CustomerService;
import com.newgen.los.service.EligibilityService;
import com.newgen.los.service.LoanService;
import com.newgen.los.service.OverdueUtilityService;
import com.newgen.los.service.ReportService;
import com.newgen.los.util.CsvExporter;
import com.newgen.los.web.LoanLensHttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MySqlWorkflowIntegrationTest {
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 1);
    private static final Pattern TEST_DATABASE_URL =
            Pattern.compile("^jdbc:mysql://[^/]+/([A-Za-z0-9_]+)(?:\\?.*)?$");

    @TempDir
    Path temporaryDirectory;

    private static Database database;
    private static LosConfiguration configuration;
    private static MySQLContainer<?> mysqlContainer;

    @BeforeAll
    static void createIsolatedSchema() throws Exception {
        configuration = new LosConfiguration();
        String localUrl = System.getenv("LOS_TEST_DB_URL");
        String localUser = System.getenv("LOS_TEST_DB_USER");
        String localPassword = System.getenv("LOS_TEST_DB_PASSWORD");
        boolean localConfigurationProvided = localUrl != null || localUser != null || localPassword != null;
        String jdbcUrl;
        String username;
        String password;

        if (localConfigurationProvided) {
            if (isBlank(localUrl) || isBlank(localUser) || isBlank(localPassword)) {
                throw new IllegalStateException(
                        "Set LOS_TEST_DB_URL, LOS_TEST_DB_USER and LOS_TEST_DB_PASSWORD together.");
            }
            jdbcUrl = localUrl;
            username = localUser;
            password = localPassword;
        } else {
            if (!DockerClientFactory.instance().isDockerAvailable()) {
                return;
            }
            mysqlContainer = new MySQLContainer<>("mysql:8.0.46")
                    .withDatabaseName("newgen_mini_los_test_container")
                    .withUsername("los_test")
                    .withPassword("los_test_password");
            mysqlContainer.start();
            jdbcUrl = mysqlContainer.getJdbcUrl();
            username = mysqlContainer.getUsername();
            password = mysqlContainer.getPassword();
        }

        String schema = isolatedSchemaName(jdbcUrl);
        try (Connection connection = DriverManager.getConnection(
                jdbcUrl, username, password)) {
            assertSchemaIsEmpty(connection);
            executeScript(connection, Path.of("02_create_tables.sql"), schema);
            executeScript(connection, Path.of("03_constraints_indexes.sql"), schema);
        }
        database = new Database(() -> DriverManager.getConnection(
                jdbcUrl, username, password));
    }

    @AfterAll
    static void stopContainer() {
        if (mysqlContainer != null) {
            mysqlContainer.stop();
        }
    }

    @Test
    void enforcesLifecycleAndRunsUtilitiesAndReportsInIsolatedMySql() throws Exception {
        Assumptions.assumeTrue(database != null,
                "Set LOS_TEST_DB_* for local MySQL integration tests or enable Docker.");
        BusinessClock clock = new BusinessClock(BUSINESS_DATE);
        CustomerRepository customerRepository = new CustomerRepository(database);
        LoanRepository loanRepository = new LoanRepository(database, customerRepository);
        CustomerService customerService = new CustomerService(customerRepository);
        LoanService loanService = new LoanService(database, customerRepository, loanRepository,
                new EligibilityService(), configuration, clock);
        CsvExporter csvExporter = new CsvExporter();

        Customer firstCustomer = customerService.create(
                "Integration Customer One", LocalDate.of(1990, 1, 1), "0000000001", null, null);
        assertThrows(IllegalArgumentException.class, () -> customerService.create(
                "Duplicate Mobile", LocalDate.of(1990, 1, 1), "0000000001", null, null));

        long firstApplication = loanService.createDraft(draft(firstCustomer.customerId()),
                "integration-test");
        assertThrows(IllegalArgumentException.class, () -> loanService.createDraft(
                draft(firstCustomer.customerId()), "integration-test"));

        assertThrows(SQLException.class, () -> database.inTransaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    UPDATE loan_application SET status = 'APPROVED' WHERE application_id = ?
                    """)) {
                statement.setLong(1, firstApplication);
                statement.executeUpdate();
            }
            return null;
        }));
        assertEquals("DRAFT", loanService.findApplication(firstApplication).orElseThrow().status());

        loanService.editDraft(firstApplication, draft(firstCustomer.customerId(), "125000"),
                "integration-test");
        Assessment assessment = loanService.submit(firstApplication, "integration-test");
        assertTrue(assessment.eligible());
        assertThrows(IllegalArgumentException.class,
                () -> loanService.review(firstApplication, false, "reviewer", " "));
        loanService.review(firstApplication, true, "reviewer", null);

        ApplicationFormService formService = new ApplicationFormService(
                loanRepository, customerRepository, temporaryDirectory.resolve("forms"));
        Path form = formService.generate(firstApplication);
        assertTrue(Files.exists(form));
        assertTrue(Files.readString(form).contains("APPLICATION FORM"));

        loanService.disburse(firstApplication, "REF-INTEGRATION-1", "integration-test");
        CoreDataPushService processBeforeRestart = new CoreDataPushService(database, loanRepository, clock);
        assertThrows(IllegalStateException.class,
                () -> loanService.disburse(firstApplication, "REF-INTEGRATION-2", "integration-test"));

        Customer secondCustomer = customerService.create(
                "Integration Customer Two", LocalDate.of(1988, 5, 5), "0000000002", null, null);
        long secondApplication = loanService.createDraft(draft(secondCustomer.customerId()),
                "integration-test");
        assertTrue(loanService.submit(secondApplication, "integration-test").eligible());
        loanService.review(secondApplication, true, "reviewer", null);
        assertThrows(SQLException.class,
                () -> loanService.disburse(secondApplication, "REF-INTEGRATION-1", "integration-test"));
        assertEquals("APPROVED", loanService.findApplication(secondApplication).orElseThrow().status());
        loanService.disburse(secondApplication, "REF-INTEGRATION-2", "integration-test");

        CoreDataPushService restartedPushService = new CoreDataPushService(database, loanRepository, clock);
        CorePushResult firstPush = restartedPushService.processPending();
        assertEquals(2, firstPush.pushed());
        assertEquals(0, firstPush.failures());
        assertEquals(0, restartedPushService.processPending().pushed());
        assertEquals(0, processBeforeRestart.processPending().pushed());
        assertEquals("EXIT", loanService.findApplication(firstApplication).orElseThrow().status());
        assertEquals("EXIT", loanService.findApplication(secondApplication).orElseThrow().status());
        assertTrue(loanRepository.findHistory(firstApplication).size() >= 5);

        Customer twoDayCustomer = customerService.create(
                "Two Day Review", LocalDate.of(1995, 3, 3), "0000000003", null, null);
        Customer threeDayCustomer = customerService.create(
                "Three Day Review", LocalDate.of(1996, 4, 4), "0000000004", null, null);
        long twoDayApplication = loanService.createDraft(draft(twoDayCustomer.customerId()),
                "integration-test");
        long threeDayApplication = loanService.createDraft(draft(threeDayCustomer.customerId()),
                "integration-test");
        assertTrue(loanService.submit(twoDayApplication, "integration-test").eligible());
        assertTrue(loanService.submit(threeDayApplication, "integration-test").eligible());
        setSubmittedAt(twoDayApplication, BUSINESS_DATE.minusDays(2).atTime(10, 0));
        setSubmittedAt(threeDayApplication, BUSINESS_DATE.minusDays(3).atTime(10, 0));

        UtilityRepository utilityRepository = new UtilityRepository(database);
        OverdueUtilityService overdue = new OverdueUtilityService(
                database, utilityRepository, clock, temporaryDirectory, csvExporter);
        OverdueRunResult firstRun = overdue.runNow();
        assertEquals(2, firstRun.applicationsProcessed());
        assertEquals(1, firstRun.alertsCreated());
        String pendingCsv = Files.readString(firstRun.csvPath());
        assertTrue(pendingCsv.contains("\"OverdueFlag\""));
        assertTrue(pendingCsv.contains("\"2\",\"N\""));
        assertTrue(pendingCsv.contains("\"3\",\"Y\""));

        OverdueRunResult secondRun = overdue.runNow();
        assertEquals(0, secondRun.alertsCreated());
        assertEquals(1, alertCount(threeDayApplication));
        assertEquals(0, alertCount(twoDayApplication));
        assertEquals(2, successfulUtilityRuns());

        ReportService reports = new ReportService(
                new ReportRepository(database), temporaryDirectory.resolve("exports"), csvExporter);
        assertFalse(reports.applicationRegister("PERSONAL", "EXIT").rows().isEmpty());
        assertFalse(reports.productPipeline().headers().isEmpty());
        assertFalse(reports.branchProductPipeline().headers().isEmpty());
        assertFalse(reports.disbursements(BUSINESS_DATE, BUSINESS_DATE, Period.DAILY, "BR-01")
                .rows().isEmpty());
        assertFalse(reports.disbursements(BUSINESS_DATE, BUSINESS_DATE, Period.MONTHLY, null)
                .rows().isEmpty());
        assertFalse(reports.disbursements(BUSINESS_DATE, BUSINESS_DATE, Period.QUARTERLY, null)
                .rows().isEmpty());
        assertEquals(1, reports.overdueReviews(BUSINESS_DATE).rows().size());
        assertEquals(2, reports.customersWithoutDisbursement().rows().size());
        assertTrue(reports.repeatApplicants().headers().size() > 0);
        assertTrue(Files.exists(reports.export("integration_report", reports.productPipeline())));

        exerciseLoanLensApi(customerRepository, loanRepository, customerService, loanService,
                reports, overdue, restartedPushService, formService, configuration, clock);
    }

    private void exerciseLoanLensApi(CustomerRepository customerRepository,
                                     LoanRepository loanRepository,
                                     CustomerService customerService,
                                     LoanService loanService,
                                     ReportService reports,
                                     OverdueUtilityService overdue,
                                     CoreDataPushService corePush,
                                     ApplicationFormService forms,
                                     LosConfiguration configuration,
                                     BusinessClock clock) throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        }
        LoanLensHttpServer server = new LoanLensHttpServer(new LoanLensHttpServer.Services(
                customerRepository, loanRepository, customerService, loanService,
                new EligibilityService(), configuration, reports, overdue, corePush, forms, clock), port);
        HttpClient client = HttpClient.newHttpClient();
        String baseUrl = "http://localhost:" + port;
        try {
            server.start();
            HttpResponse<String> customerResponse = submitForm(client, baseUrl + "/api/customers",
                    Map.of("name", "LoanLens API Customer",
                            "dateOfBirth", "1990-02-02", "mobile", "0000000099"));
            assertEquals(201, customerResponse.statusCode());
            long customerId = responseId(customerResponse.body(), "customerId");

            HttpResponse<String> applicationResponse = submitForm(client, baseUrl + "/api/applications",
                    Map.of("customerId", Long.toString(customerId), "product", "PERSONAL",
                            "branchCode", "BR-01", "branchName", "Central", "amount", "100000",
                            "tenureMonths", "24", "monthlyIncome", "100000", "obligations", "0"));
            assertEquals(201, applicationResponse.statusCode());
            long applicationId = responseId(applicationResponse.body(), "applicationId");

            HttpResponse<String> eligibilityResponse = submitForm(client,
                    baseUrl + "/api/applications/" + applicationId + "/submit", Map.of("actor", "loanlens-test"));
            assertTrue(eligibilityResponse.body().contains("\"eligible\":true"));
            assertEquals(200, submitForm(client, baseUrl + "/api/applications/" + applicationId + "/approve",
                    Map.of("reviewer", "loanlens-reviewer")).statusCode());
            HttpResponse<String> formResponse = submitForm(client,
                    baseUrl + "/api/applications/" + applicationId + "/form", Map.of());
            assertTrue(formResponse.body().contains("APPLICATION FORM"));
            assertEquals(200, submitForm(client, baseUrl + "/api/applications/" + applicationId + "/disburse",
                    Map.of("reference", "REF-LOANLENS-API-1", "actor", "loanlens-test")).statusCode());

            HttpResponse<String> pushResponse = submitForm(client,
                    baseUrl + "/api/automation/core-push", Map.of());
            assertTrue(pushResponse.body().contains("\"pushed\":1"));
            HttpResponse<String> passport = get(client, baseUrl + "/api/applications/" + applicationId);
            assertTrue(passport.body().contains("\"status\":\"EXIT\""));
            assertTrue(passport.body().contains("APPLICATION_CREATED"));
            assertEquals(200, get(client, baseUrl + "/api/dashboard").statusCode());
            assertEquals(200, get(client, baseUrl + "/api/reports?type=register").statusCode());
            HttpResponse<String> csv = get(client, baseUrl + "/api/reports/product-pipeline/csv");
            assertEquals(200, csv.statusCode());
            assertTrue(csv.body().contains("application_count"));
        } finally {
            server.close();
        }
    }

    private static HttpResponse<String> submitForm(HttpClient client, String url, Map<String, String> values)
            throws Exception {
        String encoded = values.entrySet().stream()
                .map(entry -> URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(java.util.stream.Collectors.joining("&"));
        return client.send(HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(encoded)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> get(HttpClient client, String url) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static long responseId(String json, String key) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\"" + key + "\":(\\d+)").matcher(json);
        if (!matcher.find()) {
            throw new IllegalStateException("API response omitted " + key);
        }
        return Long.parseLong(matcher.group(1));
    }

    private static ApplicationDraft draft(long customerId) {
        return draft(customerId, "100000");
    }

    private static ApplicationDraft draft(long customerId, String amount) {
        return new ApplicationDraft(customerId, LoanProduct.PERSONAL, "BR-01", "Central",
                new java.math.BigDecimal(amount), 24, new java.math.BigDecimal("100000"),
                java.math.BigDecimal.ZERO);
    }

    private static void setSubmittedAt(long applicationId, LocalDateTime value) throws SQLException {
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     UPDATE loan_application SET submitted_at = ? WHERE application_id = ?
                     """)) {
            statement.setTimestamp(1, java.sql.Timestamp.valueOf(value));
            statement.setLong(2, applicationId);
            assertEquals(1, statement.executeUpdate());
        }
    }

    private static int alertCount(long applicationId) throws SQLException {
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT COUNT(*) FROM system_alert
                     WHERE application_id = ? AND alert_type = 'OVERDUE_REVIEW'
                     """)) {
            statement.setLong(1, applicationId);
            try (ResultSet result = statement.executeQuery()) {
                assertTrue(result.next());
                return result.getInt(1);
            }
        }
    }

    private static int successfulUtilityRuns() throws SQLException {
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT COUNT(*) FROM utility_run WHERE result = 'SUCCESS'
                     """);
             ResultSet result = statement.executeQuery()) {
            assertTrue(result.next());
            return result.getInt(1);
        }
    }

    private static void executeScript(Connection connection, Path path, String schema)
            throws IOException, SQLException {
        String content = Files.readString(path).replace("USE newgen_mini_los;", "USE " + schema + ";");
        String delimiter = ";";
        StringBuilder statementText = new StringBuilder();
        List<String> lines = new ArrayList<>(content.lines().toList());
        try (Statement statement = connection.createStatement()) {
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.startsWith("--") || trimmed.isEmpty()) {
                    continue;
                }
                if (trimmed.toUpperCase(Locale.ROOT).startsWith("DELIMITER ")) {
                    delimiter = trimmed.substring("DELIMITER ".length()).trim();
                    continue;
                }
                statementText.append(line).append('\n');
                String accumulated = statementText.toString().trim();
                if (accumulated.endsWith(delimiter)) {
                    String sql = accumulated.substring(0, accumulated.length() - delimiter.length()).trim();
                    if (!sql.isEmpty()) {
                        statement.execute(sql);
                    }
                    statementText.setLength(0);
                }
            }
        }
        assertEquals(schema, connection.getCatalog());
    }

    private static String isolatedSchemaName(String jdbcUrl) {
        Matcher matcher = TEST_DATABASE_URL.matcher(jdbcUrl);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("LOS_TEST_DB_URL must name a MySQL schema explicitly.");
        }
        String schema = matcher.group(1);
        if (!schema.startsWith("newgen_mini_los_test_")) {
            throw new IllegalArgumentException(
                    "Local integration tests require a dedicated schema named newgen_mini_los_test_<suffix>.");
        }
        return schema;
    }

    private static void assertSchemaIsEmpty(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE()
                """);
             ResultSet result = statement.executeQuery()) {
            assertTrue(result.next());
            assertEquals(0, result.getInt(1),
                    "Refusing to initialize integration tests in a non-empty schema.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}

package com.newgen.los.web;

import com.newgen.los.config.BusinessClock;
import com.newgen.los.config.LosConfiguration;
import com.newgen.los.dao.CustomerRepository;
import com.newgen.los.dao.LoanRepository;
import com.newgen.los.dao.ReportRepository.Period;
import com.newgen.los.model.ApplicationDraft;
import com.newgen.los.model.Assessment;
import com.newgen.los.model.Customer;
import com.newgen.los.model.LoanProduct;
import com.newgen.los.model.ReportData;
import com.newgen.los.service.ApplicationFormService;
import com.newgen.los.service.CoreDataPushService;
import com.newgen.los.service.CustomerService;
import com.newgen.los.service.EligibilityService;
import com.newgen.los.service.LoanService;
import com.newgen.los.service.OverdueUtilityService;
import com.newgen.los.service.ReportService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.DateTimeException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LoanLensHttpServer implements AutoCloseable {
    public record Services(
            CustomerRepository customerRepository,
            LoanRepository loanRepository,
            CustomerService customers,
            LoanService loans,
            EligibilityService eligibility,
            LosConfiguration configuration,
            ReportService reports,
            OverdueUtilityService overdue,
            CoreDataPushService corePush,
            ApplicationFormService forms,
            BusinessClock clock) {
    }

    private final Services services;
    private final int port;
    private HttpServer server;
    private ExecutorService executor;

    public LoanLensHttpServer(Services services, int port) {
        this.services = services;
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("LoanLens port must be between 1 and 65535");
        }
        this.port = port;
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        executor = Executors.newFixedThreadPool(6, runnable -> {
            Thread thread = new Thread(runnable, "loanlens-http");
            thread.setDaemon(true);
            return thread;
        });
        server.setExecutor(executor);
        server.createContext("/api/automation/history", this::handle);
        server.createContext("/", this::handle);
        server.start();
    }

    public void await() throws InterruptedException {
        new CountDownLatch(1).await();
    }

    @Override
    public void close() {
        if (server != null) {
            server.stop(0);
        }
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            if (exchange.getRequestURI().getPath().startsWith("/api/")) {
                handleApi(exchange);
            } else {
                serveStatic(exchange);
            }
        } catch (IllegalArgumentException exception) {
            sendJson(exchange, 400, map("error", exception.getMessage()));
        } catch (IllegalStateException exception) {
            sendJson(exchange, 409, map("error", exception.getMessage()));
        } catch (DateTimeException exception) {
            sendJson(exchange, 400, map("error", "Date values must use yyyy-MM-dd."));
        } catch (Exception exception) {
            exception.printStackTrace(System.err);
            sendJson(exchange, 500, map("error", "Request failed; check the application log."));
        } finally {
            exchange.close();
        }
    }

    private void handleApi(HttpExchange exchange) throws Exception {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        Map<String, String> query = parseParameters(exchange.getRequestURI().getRawQuery());

        if ("GET".equals(method) && "/api/health".equals(path)) {
            sendJson(exchange, 200, map("status", "ok", "businessDate", services.clock().today()));
            return;
        }
        if ("GET".equals(method) && "/api/dashboard".equals(path)) {
            sendJson(exchange, 200, dashboard());
            return;
        }
        if ("/api/customers".equals(path)) {
            if ("GET".equals(method)) {
                String searchText = query.getOrDefault("q", "");
                var customers = searchText.isBlank()
                        ? services.customerRepository().listAll()
                        : services.customers().search(searchText);
                sendJson(exchange, 200, customers.stream().map(LoanLensHttpServer::customerView).toList());
                return;
            }
            if ("POST".equals(method)) {
                Map<String, String> form = readForm(exchange);
                Customer customer = services.customers().create(
                        required(form, "name"), LocalDate.parse(required(form, "dateOfBirth")),
                        required(form, "mobile"), form.get("address"), form.get("kycDetails"));
                sendJson(exchange, 201, customerView(customer));
                return;
            }
        }
        if ("/api/applications".equals(path)) {
            if ("GET".equals(method)) {
                sendJson(exchange, 200, services.loanRepository()
                        .searchApplications(query.get("q"), 100));
                return;
            }
            if ("POST".equals(method)) {
                long id = services.loans().createDraft(draft(readForm(exchange)), "LoanLens");
                sendJson(exchange, 201, map("applicationId", id));
                return;
            }
        }
        if ("/api/eligibility".equals(path) && "POST".equals(method)) {
            sendJson(exchange, 200, assess(readForm(exchange)));
            return;
        }
        if (path.startsWith("/api/applications/")) {
            handleApplication(exchange, path, method);
            return;
        }
        if ("/api/reports".equals(path) && "GET".equals(method)) {
            sendJson(exchange, 200, report(query));
            return;
        }
        if (path.startsWith("/api/reports/") && path.endsWith("/csv") && "GET".equals(method)) {
            downloadReport(exchange, path, query);
            return;
        }
        if ("GET".equals(method) && "/api/automation/history".equals(path)) {
            sendJson(exchange, 200, services.overdue().recentRuns());
            return;
        }
        if ("/api/automation/overdue".equals(path) && "POST".equals(method)) {
            var result = services.overdue().runNow();
            sendJson(exchange, 200, map("runId", result.runId(),
                    "applicationsProcessed", result.applicationsProcessed(),
                    "alertsCreated", result.alertsCreated(),
                    "csvName", result.csvPath().getFileName().toString()));
            return;
        }
        if ("/api/automation/overdue-csv".equals(path) && "GET".equals(method)) {
            LocalDate date = LocalDate.parse(required(query, "date"));
            Path file = Path.of(services.configuration().outputDirectory())
                    .resolve("pending_applications_" + date.format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
                            + ".csv").normalize();
            if (!Files.isRegularFile(file)) {
                throw new IllegalArgumentException("No overdue CSV exists for that business date");
            }
            sendFile(exchange, file, "text/csv; charset=utf-8");
            return;
        }
        if ("/api/automation/core-push".equals(path) && "POST".equals(method)) {
            sendJson(exchange, 200, services.corePush().processPending());
            return;
        }
        if ("/api/settings".equals(path) && "GET".equals(method)) {
            sendJson(exchange, 200, map("businessDate", services.clock().today(),
                    "businessDateSimulationEnabled", services.clock().simulationEnabled()));
            return;
        }
        if ("/api/settings/business-date".equals(path) && "POST".equals(method)) {
            services.clock().setSimulationDate(LocalDate.parse(required(readForm(exchange), "date")));
            sendJson(exchange, 200, map("businessDate", services.clock().today()));
            return;
        }
        sendJson(exchange, 404, map("error", "API route not found"));
    }

    private Map<String, Object> dashboard() throws SQLException {
        ReportData pipeline = services.reports().productPipeline();
        ReportData overdue = services.reports().overdueReviews(services.clock().today());
        List<?> applications = services.loanRepository().searchApplications(null, 8);
        return map("businessDate", services.clock().today(),
                "productPipeline", pipeline,
                "branchPipeline", services.reports().branchProductPipeline(),
                "overdueCount", overdue.rows().size(),
                "recentApplications", applications,
                "businessDateSimulationEnabled", services.clock().simulationEnabled());
    }

    private void handleApplication(HttpExchange exchange, String path, String method) throws Exception {
        String[] parts = path.split("/");
        if (parts.length < 4) {
            sendJson(exchange, 404, map("error", "Application route not found"));
            return;
        }
        long id = Long.parseLong(parts[3]);
        if (parts.length == 4 && "GET".equals(method)) {
            var application = services.loans().findApplication(id)
                    .orElseThrow(() -> new IllegalArgumentException("Application not found"));
            sendJson(exchange, 200, map("application", application,
                    "history", services.loanRepository().findHistory(id),
                    "eligibilityReasonsJson",
                    services.loanRepository().findEligibilityReasonsJson(id).orElse("[]")));
            return;
        }
        if (parts.length == 5 && "POST".equals(method)) {
            String action = parts[4];
            Map<String, String> form = readForm(exchange);
            switch (action) {
                case "edit" -> services.loans().editDraft(id, draft(form), "LoanLens");
                case "submit" -> {
                    Assessment assessment = services.loans().submit(id, required(form, "actor"));
                    sendJson(exchange, 200, assessment);
                    return;
                }
                case "approve" -> services.loans().review(
                        id, true, required(form, "reviewer"), null);
                case "reject" -> services.loans().review(
                        id, false, required(form, "reviewer"), required(form, "reason"));
                case "disburse" -> services.loans().disburse(
                        id, required(form, "reference"), required(form, "actor"));
                case "form" -> {
                    Path formPath = services.forms().generate(id);
                    sendFile(exchange, formPath, "text/plain; charset=utf-8");
                    return;
                }
                default -> {
                    sendJson(exchange, 404, map("error", "Application action not found"));
                    return;
                }
            }
            sendJson(exchange, 200, map("applicationId", id, "status", "updated"));
            return;
        }
        sendJson(exchange, 404, map("error", "Application route not found"));
    }

    private Assessment assess(Map<String, String> form) throws SQLException {
        long customerId = Long.parseLong(required(form, "customerId"));
        Customer customer = services.customerRepository().findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found"));
        ApplicationDraft draft = draft(form);
        return services.eligibility().assess(customer, draft,
                services.configuration().rulesFor(draft.product()), services.clock().today());
    }

    private Map<String, Object> report(Map<String, String> query) throws SQLException {
        String type = required(query, "type");
        ReportData data = reportData(type, query);
        return map("type", type, "headers", data.headers(), "rows", data.rows());
    }

    private void downloadReport(HttpExchange exchange, String path, Map<String, String> query)
            throws SQLException, IOException {
        String type = path.substring("/api/reports/".length(), path.length() - "/csv".length());
        ReportData data = reportData(type, query);
        Path csv = services.reports().export("loanlens_" + type, data);
        sendFile(exchange, csv, "text/csv; charset=utf-8");
    }

    private ReportData reportData(String type, Map<String, String> query) throws SQLException {
        return switch (type) {
            case "register" -> services.reports().applicationRegister(query.get("product"), query.get("status"));
            case "product-pipeline" -> services.reports().productPipeline();
            case "branch-pipeline" -> services.reports().branchProductPipeline();
            case "disbursements" -> services.reports().disbursements(
                    LocalDate.parse(required(query, "startDate")),
                    LocalDate.parse(required(query, "endDate")),
                    Period.valueOf(required(query, "period").toUpperCase(Locale.ROOT)),
                    query.get("branch"));
            case "overdue" -> services.reports().overdueReviews(services.clock().today());
            case "no-disbursement" -> services.reports().customersWithoutDisbursement();
            case "repeat-applicants" -> services.reports().repeatApplicants();
            default -> throw new IllegalArgumentException("Unknown report type: " + type);
        };
    }

    private void serveStatic(HttpExchange exchange) throws IOException {
        if (!"GET".equals(exchange.getRequestMethod())) {
            sendJson(exchange, 405, map("error", "Method not allowed"));
            return;
        }
        String path = exchange.getRequestURI().getPath();
        String resource = switch (path) {
            case "/", "/index.html" -> "/loanlens/index.html";
            case "/assets/app.css" -> "/loanlens/app.css";
            case "/assets/app.js" -> "/loanlens/app.js";
            default -> null;
        };
        if (resource == null) {
            sendJson(exchange, 404, map("error", "Page not found"));
            return;
        }
        try (var input = LoanLensHttpServer.class.getResourceAsStream(resource)) {
            if (input == null) {
                sendJson(exchange, 404, map("error", "LoanLens asset not found"));
                return;
            }
            byte[] content = input.readAllBytes();
            String contentType = resource.endsWith(".css") ? "text/css; charset=utf-8"
                    : resource.endsWith(".js") ? "text/javascript; charset=utf-8"
                    : "text/html; charset=utf-8";
            exchange.getResponseHeaders().set("Content-Type", contentType);
            setSecurityHeaders(exchange);
            exchange.sendResponseHeaders(200, content.length);
            exchange.getResponseBody().write(content);
        }
    }

    private static ApplicationDraft draft(Map<String, String> fields) {
        return new ApplicationDraft(Long.parseLong(required(fields, "customerId")),
                LoanProduct.valueOf(required(fields, "product").toUpperCase(Locale.ROOT)),
                fields.getOrDefault("branchCode", "BR-01"),
                fields.getOrDefault("branchName", "Central"),
                new java.math.BigDecimal(required(fields, "amount")),
                Integer.parseInt(required(fields, "tenureMonths")),
                new java.math.BigDecimal(required(fields, "monthlyIncome")),
                new java.math.BigDecimal(fields.getOrDefault("obligations", "0")));
    }

    private static Map<String, Object> customerView(Customer customer) {
        return map("customerId", customer.customerId(), "name", customer.name(),
                "dateOfBirth", customer.dateOfBirth(), "mobile", customer.mobile(),
                "address", customer.address());
    }

    private static Map<String, String> readForm(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(65_537);
        if (body.length > 65_536) {
            throw new IllegalArgumentException("Request body exceeds 64 KB");
        }
        return parseParameters(new String(body, StandardCharsets.UTF_8));
    }

    private static Map<String, String> parseParameters(String encoded) {
        Map<String, String> values = new LinkedHashMap<>();
        if (encoded == null || encoded.isBlank()) {
            return values;
        }
        for (String pair : encoded.split("&")) {
            String[] parts = pair.split("=", 2);
            String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            String value = parts.length == 1 ? "" : URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
            values.put(key, value);
        }
        return values;
    }

    private static String required(Map<String, String> fields, String name) {
        String value = fields.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Required field is missing: " + name);
        }
        return value.trim();
    }

    private static Map<String, Object> map(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put((String) values[i], values[i + 1]);
        }
        return result;
    }

    private static void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] content = JsonCodec.encode(body).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        setSecurityHeaders(exchange);
        exchange.sendResponseHeaders(status, content.length);
        exchange.getResponseBody().write(content);
    }

    private static void sendFile(HttpExchange exchange, Path path, String contentType) throws IOException {
        byte[] content = Files.readAllBytes(path);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Content-Disposition",
                "attachment; filename=\"" + path.getFileName().toString().replace("\"", "") + "\"");
        setSecurityHeaders(exchange);
        exchange.sendResponseHeaders(200, content.length);
        exchange.getResponseBody().write(content);
    }

    private static void setSecurityHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Content-Security-Policy",
                "default-src 'self'; style-src 'self'; script-src 'self'; connect-src 'self'; object-src 'none'");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
    }
}

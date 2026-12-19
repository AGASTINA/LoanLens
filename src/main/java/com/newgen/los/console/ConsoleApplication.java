package com.newgen.los.console;

import com.newgen.los.config.BusinessClock;
import com.newgen.los.dao.LoanRepository;
import com.newgen.los.dao.ReportRepository.Period;
import com.newgen.los.model.ApplicationDetails;
import com.newgen.los.model.ApplicationDraft;
import com.newgen.los.model.ApplicationHistoryEntry;
import com.newgen.los.model.Assessment;
import com.newgen.los.model.CorePushResult;
import com.newgen.los.model.Customer;
import com.newgen.los.model.LoanProduct;
import com.newgen.los.model.OverdueRunResult;
import com.newgen.los.model.PendingReview;
import com.newgen.los.model.ReportData;
import com.newgen.los.service.ApplicationFormService;
import com.newgen.los.service.CoreDataPushService;
import com.newgen.los.service.CustomerService;
import com.newgen.los.service.LoanService;
import com.newgen.los.service.OverdueUtilityService;
import com.newgen.los.service.ReportService;
import com.newgen.los.util.MoneyFormatter;
import com.newgen.los.util.ReportPresenter;

import java.io.EOFException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Scanner;

public final class ConsoleApplication {
    private final Scanner input;
    private final CustomerService customers;
    private final LoanService loans;
    private final LoanRepository loanRepository;
    private final ReportService reports;
    private final OverdueUtilityService overdueUtility;
    private final CoreDataPushService coreDataPush;
    private final ApplicationFormService forms;
    private final BusinessClock clock;
    private Long selectedCustomerId;

    public ConsoleApplication(Scanner input, CustomerService customers, LoanService loans,
                              LoanRepository loanRepository, ReportService reports,
                              OverdueUtilityService overdueUtility, CoreDataPushService coreDataPush,
                              ApplicationFormService forms, BusinessClock clock) {
        this.input = input;
        this.customers = customers;
        this.loans = loans;
        this.loanRepository = loanRepository;
        this.reports = reports;
        this.overdueUtility = overdueUtility;
        this.coreDataPush = coreDataPush;
        this.forms = forms;
        this.clock = clock;
    }

    public void run() {
        System.out.println("Newgen Mini Loan Origination System");
        while (true) {
            printMenu();
            try {
                int choice = readInt("Select an option: ", 1, 14);
                if (choice == 14) {
                    System.out.println("Goodbye.");
                    return;
                }
                handle(choice);
            } catch (NoSuchElementException | EOFException exception) {
                System.out.println("\nInput closed. Exiting.");
                return;
            } catch (Exception exception) {
                printError(exception);
            }
        }
    }

    private void handle(int choice) throws Exception {
        switch (choice) {
            case 1 -> registerCustomer();
            case 2 -> searchCustomer();
            case 3 -> createApplication();
            case 4 -> editDraft();
            case 5 -> submitApplication();
            case 6 -> reviewQueue();
            case 7 -> decideApplication();
            case 8 -> generateApplicationForm();
            case 9 -> disburseApplication();
            case 10 -> showApplicationStatus();
            case 11 -> showReports();
            case 12 -> runOverdueUtility();
            case 13 -> processCorePush();
            default -> throw new IllegalArgumentException("Select a menu option from 1 to 14");
        }
    }

    private void printMenu() {
        System.out.println();
        if (selectedCustomerId != null) {
            System.out.println("Selected customer ID: " + selectedCustomerId);
        }
        System.out.println("""
                1. Register customer
                2. Search and select customer
                3. Create loan application draft
                4. Edit draft application
                5. Assess eligibility and submit
                6. Review queue
                7. Credit approval or rejection
                8. Generate Application Form
                9. Disburse approved loan
                10. Application status and history
                11. Reports
                12. Run overdue utility
                13. Process CoreDataPush queue
                14. Exit""");
    }

    private void registerCustomer() throws Exception {
        String name = readRequired("Customer full name: ");
        LocalDate dateOfBirth = readDate("Date of birth (yyyy-MM-dd): ");
        String mobile = readRequired("10-digit mobile number: ");
        String address = readOptional("Address (optional): ");
        String kycDetails = readOptional("KYC details (optional): ");
        Customer customer = customers.create(name, dateOfBirth, mobile, address, kycDetails);
        selectedCustomerId = customer.customerId();
        System.out.println("Customer registered. ID: " + customer.customerId());
    }

    private void searchCustomer() throws Exception {
        String searchText = readRequired("Search by customer ID, name or mobile: ");
        List<Customer> matches = customers.search(searchText);
        if (matches.isEmpty()) {
            selectedCustomerId = null;
            System.out.println("No customers found.");
            return;
        }
        printCustomers(matches);
        long customerId = readLong("Enter the customer ID to select: ");
        if (matches.stream().noneMatch(customer -> customer.customerId() == customerId)) {
            throw new IllegalArgumentException("Select an ID from the search results");
        }
        selectedCustomerId = customerId;
        System.out.println("Selected customer " + customerId + ".");
    }

    private void createApplication() throws Exception {
        if (selectedCustomerId == null) {
            System.out.println("Select a customer first.");
            searchCustomer();
            if (selectedCustomerId == null) {
                return;
            }
        }
        ApplicationDraft draft = readDraft(selectedCustomerId);
        long applicationId = loans.createDraft(draft, readRequired("Created by (operator): "));
        System.out.println("Draft created. Application ID: " + applicationId);
    }

    private void editDraft() throws Exception {
        long applicationId = readLong("Application ID: ");
        ApplicationDetails current = loans.findApplication(applicationId)
                .orElseThrow(() -> new IllegalArgumentException("Application not found"));
        if (!"DRAFT".equals(current.status())) {
            throw new IllegalStateException("Only a DRAFT application can be edited");
        }
        ApplicationDraft edited = readDraft(current.customerId());
        loans.editDraft(applicationId, edited, readRequired("Updated by (operator): "));
        System.out.println("Draft updated.");
    }

    private void submitApplication() throws Exception {
        long applicationId = readLong("Application ID: ");
        Assessment assessment = loans.submit(applicationId, readRequired("Submitted by (operator): "));
        System.out.println("Assessment: " + (assessment.eligible() ? "ELIGIBLE" : "NOT ELIGIBLE"));
        if (assessment.emi() != null) {
            System.out.println("Proposed EMI: INR " + MoneyFormatter.format(assessment.emi()));
        }
        if (assessment.foirPercentage() != null) {
            System.out.println("FOIR: " + assessment.foirPercentage().toPlainString() + "%");
        }
        if (!assessment.reasons().isEmpty()) {
            assessment.reasons().forEach(reason -> System.out.println("- " + reason));
        }
        System.out.println(assessment.eligible()
                ? "Application moved to UNDER_REVIEW."
                : "Application rejected by eligibility rules.");
    }

    private void reviewQueue() throws Exception {
        List<PendingReview> pending = loanRepository.findPendingReviews();
        if (pending.isEmpty()) {
            System.out.println("No applications are awaiting review.");
            return;
        }
        System.out.printf("%-8s %-22s %-24s %-18s %-20s%n",
                "ID", "Application", "Customer", "Requested (INR)", "Submitted");
        for (PendingReview application : pending) {
            System.out.printf("%-8d %-22s %-24s %-18s %-20s%n",
                    application.applicationId(), application.applicationNumber(),
                    application.customerName(), MoneyFormatter.format(application.requestedAmount()),
                    application.submittedAt());
        }
        long applicationId = readLong("Enter an application ID to inspect, or 0 to return: ");
        if (applicationId == 0) {
            return;
        }
        ApplicationDetails details = loans.findApplication(applicationId)
                .orElseThrow(() -> new IllegalArgumentException("Application not found"));
        if (!"UNDER_REVIEW".equals(details.status())) {
            throw new IllegalStateException("That application is no longer awaiting review");
        }
        printApplication(details);
        System.out.println("Use option 7 to record the credit decision.");
    }

    private void decideApplication() throws Exception {
        long applicationId = readLong("Application ID: ");
        ApplicationDetails application = loans.findApplication(applicationId)
                .orElseThrow(() -> new IllegalArgumentException("Application not found"));
        if (!"UNDER_REVIEW".equals(application.status())) {
            throw new IllegalStateException("Only an UNDER_REVIEW application can be decided");
        }
        printApplication(application);
        boolean approve = readYesNo("Approve this application? (y/n): ");
        String reviewer = readRequired("Reviewer code/name: ");
        String reason = approve ? null : readRequired("Mandatory rejection reason: ");
        loans.review(applicationId, approve, reviewer, reason);
        if (approve) {
            try {
                Path form = forms.generate(applicationId);
                System.out.println("Application approved. Application Form generated: " + form);
            } catch (Exception exception) {
                System.err.println("Application was approved, but the form could not be generated: "
                        + exception.getMessage());
                throw exception;
            }
        } else {
            System.out.println("Application rejected. The decision and reason were recorded.");
        }
    }

    private void generateApplicationForm() throws Exception {
        long applicationId = readLong("Application ID: ");
        System.out.println("Application Form generated: " + forms.generate(applicationId));
    }

    private void disburseApplication() throws Exception {
        long applicationId = readLong("Application ID: ");
        String reference = readRequired("Unique disbursement reference: ");
        String operator = readRequired("Disbursed by (operator): ");
        loans.disburse(applicationId, reference, operator);
        System.out.println("Disbursement recorded. CoreDataPush will transfer it automatically.");
    }

    private void showApplicationStatus() throws Exception {
        long applicationId = readLong("Application ID: ");
        ApplicationDetails application = loans.findApplication(applicationId)
                .orElseThrow(() -> new IllegalArgumentException("Application not found"));
        printApplication(application);
        List<ApplicationHistoryEntry> history = loanRepository.findHistory(applicationId);
        System.out.println("History:");
        if (history.isEmpty()) {
            System.out.println("No history records found.");
            return;
        }
        for (ApplicationHistoryEntry entry : history) {
            System.out.printf("%s | %s -> %s | %s | %s%n",
                    entry.performedAt(), entry.oldStatus() == null ? "-" : entry.oldStatus(),
                    entry.newStatus(), entry.action(), nullToEmpty(entry.remarks()));
        }
    }

    private void showReports() throws Exception {
        System.out.println("""
                Reports:
                1. Application register
                2. Loan pipeline summaries
                3. Disbursements by date range/period/branch
                4. Overdue applications
                5. Customers with applications but no disbursement
                6. Repeat applicants
                0. Return""");
        int choice = readInt("Select report: ", 0, 6);
        switch (choice) {
            case 0 -> { }
            case 1 -> {
                String product = readOptional("Product filter (PERSONAL/EDUCATION, blank for all): ");
                String status = readOptional("Status filter (blank for all): ");
                showAndOfferExport("application_register",
                        "Application register",
                        reports.applicationRegister(product, status));
            }
            case 2 -> {
                showAndOfferExport("pipeline_by_product_status", "Pipeline by product/status",
                        reports.productPipeline());
                showAndOfferExport("pipeline_by_branch_product", "Pipeline by branch/product",
                        reports.branchProductPipeline());
            }
            case 3 -> {
                LocalDate start = readDate("Start date (yyyy-MM-dd): ");
                LocalDate end = readDate("End date (yyyy-MM-dd): ");
                Period period = readEnum("Period (DAILY, MONTHLY, QUARTERLY): ", Period.class);
                String branch = readOptional("Branch code filter (blank for all): ");
                showAndOfferExport("disbursements_" + period.name().toLowerCase(Locale.ROOT),
                        "Disbursements by " + period,
                        reports.disbursements(start, end, period, branch));
            }
            case 4 -> showAndOfferExport("overdue_reviews", "Overdue reviews as of " + clock.today(),
                    reports.overdueReviews(clock.today()));
            case 5 -> showAndOfferExport("customers_without_disbursement",
                    "Customers with applications but no disbursement",
                    reports.customersWithoutDisbursement());
            case 6 -> showAndOfferExport("repeat_applicants", "Repeat applicants",
                    reports.repeatApplicants());
            default -> throw new IllegalStateException("Unexpected report option");
        }
    }

    private void showAndOfferExport(String reportName, String title, ReportData data) throws Exception {
        ReportPresenter.print(title, data);
        if (readYesNo("Export this report to CSV? (y/n): ")) {
            System.out.println("CSV created: " + reports.export(reportName, data));
        }
    }

    private void runOverdueUtility() throws Exception {
        OverdueRunResult result = overdueUtility.runNow();
        System.out.println("Overdue utility completed. Run ID: " + result.runId()
                + ", pending applications: " + result.applicationsProcessed()
                + ", new alerts: " + result.alertsCreated()
                + ", CSV: " + result.csvPath());
    }

    private void processCorePush() throws Exception {
        CorePushResult result = coreDataPush.processPending();
        System.out.println("CoreDataPush completed. Pushed: " + result.pushed()
                + ", failed: " + result.failures());
    }

    private ApplicationDraft readDraft(long customerId) {
        LoanProduct product = readEnum("Product (PERSONAL or EDUCATION): ", LoanProduct.class);
        String branchCode = readOptional("Branch code (optional): ");
        String branchName = readOptional("Branch name (optional): ");
        BigDecimal requestedAmount = readPositiveMoney("Requested amount (INR): ");
        int tenureMonths = readPositiveInt("Tenure in months: ");
        BigDecimal monthlyIncome = readPositiveMoney("Monthly net income (INR): ");
        BigDecimal obligations = readNonNegativeMoney("Existing monthly obligations (INR): ");
        return new ApplicationDraft(customerId, product, branchCode, branchName,
                requestedAmount, tenureMonths, monthlyIncome, obligations);
    }

    private void printCustomers(List<Customer> matches) {
        System.out.printf("%-8s %-26s %-12s %-12s%n", "ID", "Name", "Mobile", "DOB");
        for (Customer customer : matches) {
            System.out.printf("%-8d %-26s %-12s %-12s%n", customer.customerId(),
                    customer.name(), customer.mobile(), customer.dateOfBirth());
        }
    }

    private void printApplication(ApplicationDetails application) {
        System.out.println("Application " + application.applicationNumber()
                + " (ID " + application.applicationId() + ")");
        System.out.println("Customer: " + application.customerName() + " (ID "
                + application.customerId() + ")");
        System.out.println("Product/status: " + application.product() + " / " + application.status());
        System.out.println("Branch: " + nullToEmpty(application.branchCode()) + " "
                + nullToEmpty(application.branchName()));
        System.out.println("Requested: INR " + MoneyFormatter.format(application.requestedAmount())
                + " over " + application.tenureMonths() + " months");
        System.out.println("Monthly income: INR " + MoneyFormatter.format(application.monthlyIncome())
                + "; obligations: INR " + MoneyFormatter.format(application.existingMonthlyObligations()));
        if (application.proposedEmi() != null) {
            System.out.println("Rate: " + application.annualInterestRate() + "%; EMI: INR "
                    + MoneyFormatter.format(application.proposedEmi()) + "; FOIR: "
                    + application.foirPercentage() + "%");
        }
    }

    private String readRequired(String prompt) {
        while (true) {
            String value = readLine(prompt);
            if (!value.isBlank()) {
                return value;
            }
            System.out.println("A value is required.");
        }
    }

    private String readOptional(String prompt) {
        String value = readLine(prompt);
        return value.isBlank() ? null : value;
    }

    private String readLine(String prompt) {
        System.out.print(prompt);
        if (!input.hasNextLine()) {
            throw new NoSuchElementException("No more console input");
        }
        return input.nextLine().trim();
    }

    private int readInt(String prompt, int minimum, int maximum) {
        while (true) {
            try {
                int value = Integer.parseInt(readLine(prompt));
                if (value >= minimum && value <= maximum) {
                    return value;
                }
            } catch (NumberFormatException ignored) {
                // Re-prompt on malformed console input.
            }
            System.out.println("Enter a whole number from " + minimum + " to " + maximum + ".");
        }
    }

    private int readPositiveInt(String prompt) {
        return readInt(prompt, 1, 1200);
    }

    private long readLong(String prompt) {
        while (true) {
            try {
                long value = Long.parseLong(readLine(prompt));
                if (value >= 0) {
                    return value;
                }
            } catch (NumberFormatException ignored) {
                // Re-prompt on malformed console input.
            }
            System.out.println("Enter a non-negative whole number.");
        }
    }

    private BigDecimal readPositiveMoney(String prompt) {
        while (true) {
            BigDecimal value = readMoney(prompt);
            if (value.signum() > 0) {
                return value;
            }
            System.out.println("Amount must be greater than zero.");
        }
    }

    private BigDecimal readNonNegativeMoney(String prompt) {
        while (true) {
            BigDecimal value = readMoney(prompt);
            if (value.signum() >= 0) {
                return value;
            }
            System.out.println("Amount cannot be negative.");
        }
    }

    private BigDecimal readMoney(String prompt) {
        while (true) {
            try {
                return new BigDecimal(readLine(prompt));
            } catch (NumberFormatException exception) {
                System.out.println("Enter a valid monetary amount, for example 25000.00.");
            }
        }
    }

    private LocalDate readDate(String prompt) {
        while (true) {
            try {
                return LocalDate.parse(readLine(prompt));
            } catch (DateTimeParseException exception) {
                System.out.println("Enter a valid date in yyyy-MM-dd format.");
            }
        }
    }

    private boolean readYesNo(String prompt) {
        while (true) {
            String answer = readLine(prompt).toLowerCase(Locale.ROOT);
            if (answer.equals("y") || answer.equals("yes")) {
                return true;
            }
            if (answer.equals("n") || answer.equals("no")) {
                return false;
            }
            System.out.println("Enter y or n.");
        }
    }

    private <T extends Enum<T>> T readEnum(String prompt, Class<T> enumType) {
        while (true) {
            try {
                return Enum.valueOf(enumType, readLine(prompt).toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                System.out.println("Enter one of: " + String.join(", ",
                        java.util.Arrays.stream(enumType.getEnumConstants())
                                .map(Enum::name).toList()));
            }
        }
    }

    private void printError(Exception exception) {
        String message = exception.getMessage();
        if (exception instanceof SQLException sqlException) {
            message += " (SQLState " + sqlException.getSQLState()
                    + ", error " + sqlException.getErrorCode() + ")";
        }
        System.err.println("Operation failed: " + (message == null ? exception.getClass().getSimpleName() : message));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}

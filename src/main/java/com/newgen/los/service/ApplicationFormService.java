package com.newgen.los.service;

import com.newgen.los.config.LosConfiguration;
import com.newgen.los.dao.CustomerRepository;
import com.newgen.los.dao.LoanRepository;
import com.newgen.los.model.ApplicationDetails;
import com.newgen.los.model.Customer;
import com.newgen.los.util.MoneyFormatter;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;

public final class ApplicationFormService {
    private final LoanRepository loans;
    private final CustomerRepository customers;
    private final Path outputDirectory;

    public ApplicationFormService(LoanRepository loans, CustomerRepository customers,
                                  LosConfiguration configuration) {
        this(loans, customers, Path.of(configuration.outputDirectory()).resolve("application-forms"));
    }

    public ApplicationFormService(LoanRepository loans, CustomerRepository customers, Path outputDirectory) {
        this.loans = loans;
        this.customers = customers;
        this.outputDirectory = outputDirectory;
    }

    public Path generate(long applicationId) throws Exception {
        ApplicationDetails application = loans.findById(applicationId)
                .orElseThrow(() -> new IllegalArgumentException("Application not found"));
        if (!"APPROVED".equals(application.status())) {
            throw new IllegalStateException("Application Form is available after credit approval");
        }
        Customer customer = customers.findById(application.customerId())
                .orElseThrow(() -> new IllegalStateException("Customer not found for application"));
        Files.createDirectories(outputDirectory);
        String fileName = application.applicationNumber().replaceAll("[^A-Za-z0-9._-]", "_") + ".txt";
        Path form = outputDirectory.resolve(fileName);
        Files.writeString(form, render(application, customer), StandardCharsets.UTF_8);
        return form;
    }

    private String render(ApplicationDetails application, Customer customer) {
        return """
                LOANLENS
                LOAN APPLICATION FORM

                Application number: %s
                Application status: %s
                Customer ID: %d
                Customer name: %s
                Date of birth: %s
                Mobile: %s
                Address: %s

                Product: %s
                Branch: %s (%s)
                Requested amount: INR %s
                Tenure: %d months
                Monthly income: INR %s
                Existing monthly obligations: INR %s
                Annual interest rate: %s%%
                Proposed EMI: INR %s
                FOIR: %s%%

                Customer declaration: The information provided above is accurate to the best of my knowledge.

                Applicant signature: __________________________    Date: ______________
                """.formatted(
                application.applicationNumber(),
                displayStatus(application.status()),
                customer.customerId(),
                customer.name(),
                customer.dateOfBirth().format(DateTimeFormatter.ISO_LOCAL_DATE),
                customer.mobile(),
                nullToEmpty(customer.address()),
                application.product(),
                nullToEmpty(application.branchCode()),
                nullToEmpty(application.branchName()),
                MoneyFormatter.format(application.requestedAmount()),
                application.tenureMonths(),
                MoneyFormatter.format(application.monthlyIncome()),
                MoneyFormatter.format(application.existingMonthlyObligations()),
                nullToEmpty(application.annualInterestRate()),
                MoneyFormatter.format(application.proposedEmi()),
                nullToEmpty(application.foirPercentage()));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String displayStatus(String status) {
        return switch (status) {
            case "UNDER_REVIEW" -> "Under review";
            case "APPROVED" -> "Approved";
            case "REJECTED" -> "Rejected";
            case "DISBURSED" -> "Disbursed";
            case "EXIT" -> "Exited";
            default -> "Draft";
        };
    }

    private static String nullToEmpty(java.math.BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }
}

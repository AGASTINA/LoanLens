package com.newgen.los.service;

import com.newgen.los.dao.CustomerRepository;
import com.newgen.los.model.Customer;

import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

public final class CustomerService {
    private final CustomerRepository customers;

    public CustomerService(CustomerRepository customers) {
        this.customers = customers;
    }

    public Customer create(String name, LocalDate dateOfBirth, String mobile, String address, String kycDetails)
            throws Exception {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Customer name is required");
        }
        if (dateOfBirth == null) {
            throw new IllegalArgumentException("Date of birth is required");
        }
        String normalizedMobile = validateMobile(mobile);
        try {
            return customers.create(name.trim(), Date.valueOf(dateOfBirth), normalizedMobile,
                    address, kycDetails);
        } catch (SQLException exception) {
            if (exception.getErrorCode() == 1062) {
                throw new IllegalArgumentException("Mobile number is already registered", exception);
            }
            throw exception;
        }
    }

    public static String validateMobile(String mobile) {
        String normalized = mobile == null ? "" : mobile.trim();
        if (!normalized.matches("\\d{10}")) {
            throw new IllegalArgumentException("Mobile must contain exactly 10 digits");
        }
        return normalized;
    }

    public List<Customer> search(String searchText) throws SQLException {
        if (searchText == null || searchText.isBlank()) {
            throw new IllegalArgumentException("Enter a customer ID, name or mobile number");
        }
        return customers.search(searchText);
    }
}

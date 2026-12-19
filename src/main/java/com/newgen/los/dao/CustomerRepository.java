package com.newgen.los.dao;

import com.newgen.los.config.Database;
import com.newgen.los.model.Customer;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class CustomerRepository {
    private final Database database;

    public CustomerRepository(Database database) {
        this.database = database;
    }

    public Customer create(String name, Date dateOfBirth, String mobile, String address, String kycDetails)
            throws Exception {
        return database.inTransaction(connection -> insert(connection, name, dateOfBirth, mobile, address, kycDetails));
    }

    public Customer insert(Connection connection, String name, Date dateOfBirth, String mobile,
                           String address, String kycDetails) throws SQLException {
        String sql = """
                INSERT INTO customer (name, date_of_birth, mobile, address, kyc_details)
                VALUES (?, ?, ?, ?, ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name);
            statement.setDate(2, dateOfBirth);
            statement.setString(3, mobile);
            statement.setString(4, address);
            statement.setString(5, kycDetails);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Customer insert did not return an ID");
                }
                return findById(connection, keys.getLong(1))
                        .orElseThrow(() -> new SQLException("Inserted customer could not be read"));
            }
        }
    }

    public Optional<Customer> findById(long customerId) throws SQLException {
        try (Connection connection = database.openConnection()) {
            return findById(connection, customerId);
        }
    }

    public Optional<Customer> findById(Connection connection, long customerId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT customer_id, name, date_of_birth, mobile, address, kyc_details
                FROM customer
                WHERE customer_id = ?
                """)) {
            statement.setLong(1, customerId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? Optional.of(mapCustomer(result)) : Optional.empty();
            }
        }
    }

    public List<Customer> search(String searchText) throws SQLException {
        String filter = searchText.trim();
        String searchPattern = "%" + filter + "%";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT customer_id, name, date_of_birth, mobile, address, kyc_details
                     FROM customer
                     WHERE CAST(customer_id AS CHAR) = ?
                        OR mobile LIKE ?
                        OR LOWER(name) LIKE LOWER(?)
                     ORDER BY customer_id
                     """)) {
            statement.setString(1, filter);
            statement.setString(2, searchPattern);
            statement.setString(3, searchPattern);
            try (ResultSet result = statement.executeQuery()) {
                List<Customer> customers = new ArrayList<>();
                while (result.next()) {
                    customers.add(mapCustomer(result));
                }
                return customers;
            }
        }
    }

    public List<Customer> listAll() throws SQLException {
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT customer_id, name, date_of_birth, mobile, address, kyc_details
                     FROM customer
                     ORDER BY customer_id
                     """);
             ResultSet result = statement.executeQuery()) {
            List<Customer> customers = new ArrayList<>();
            while (result.next()) {
                customers.add(mapCustomer(result));
            }
            return customers;
        }
    }

    private Customer mapCustomer(ResultSet result) throws SQLException {
        Date dob = result.getDate("date_of_birth");
        return new Customer(
                result.getLong("customer_id"),
                result.getString("name"),
                dob.toLocalDate(),
                result.getString("mobile"),
                result.getString("address"),
                result.getString("kyc_details"));
    }
}

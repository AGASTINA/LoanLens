package com.newgen.los.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class Database {
    private final LosConfiguration configuration;
    private final ConnectionFactory connectionFactory;

    public Database(LosConfiguration configuration) {
        this.configuration = configuration;
        this.connectionFactory = null;
    }

    public Database(ConnectionFactory connectionFactory) {
        this.configuration = null;
        this.connectionFactory = java.util.Objects.requireNonNull(connectionFactory);
    }

    public Connection openConnection() throws SQLException {
        if (connectionFactory != null) {
            return connectionFactory.open();
        }
        String password = configuration.databasePassword();
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("Set LOS_DB_PASSWORD in the environment before starting the application.");
        }
        return DriverManager.getConnection(
                configuration.databaseUrl(),
                configuration.databaseUser(),
                password);
    }

    public <T> T inTransaction(SqlWork<T> work) throws Exception {
        try (Connection connection = openConnection()) {
            connection.setAutoCommit(false);
            try {
                T result = work.execute(connection);
                connection.commit();
                return result;
            } catch (Exception exception) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackException) {
                    exception.addSuppressed(rollbackException);
                }
                throw exception;
            }
        }
    }

    @FunctionalInterface
    public interface SqlWork<T> {
        T execute(Connection connection) throws Exception;
    }

    @FunctionalInterface
    public interface ConnectionFactory {
        Connection open() throws SQLException;
    }
}

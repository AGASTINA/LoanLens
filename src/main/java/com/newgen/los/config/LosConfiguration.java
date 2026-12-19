package com.newgen.los.config;

import com.newgen.los.model.LoanProduct;
import com.newgen.los.model.ProductRules;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LosConfiguration {
    private static final Pattern DATABASE_NAME =
            Pattern.compile("^jdbc:mysql://[^/]+/([A-Za-z0-9_]+)(?:\\?.*)?$");
    private final Properties properties = new Properties();

    public LosConfiguration() throws IOException {
        try (InputStream input = LosConfiguration.class.getResourceAsStream("/application.properties")) {
            if (input == null) {
                throw new IOException("Missing application.properties");
            }
            properties.load(input);
        }
    }

    public String databaseUrl() {
        return value("LOS_DB_URL", "db.url");
    }

    public String databaseUser() {
        return value("LOS_DB_USER", "db.user");
    }

    public String databasePassword() {
        return System.getenv("LOS_DB_PASSWORD");
    }

    public LocalDate businessDate() {
        String configuredDate = value("LOS_BUSINESS_DATE", "business.date");
        if (configuredDate.isBlank()) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(configuredDate);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("LOS_BUSINESS_DATE must use yyyy-MM-dd", exception);
        }
    }

    public boolean hasBusinessDateOverride() {
        return !value("LOS_BUSINESS_DATE", "business.date").isBlank();
    }

    public boolean loanLensDemoMode() {
        if (!Boolean.parseBoolean(System.getenv("LOANLENS_DEMO_MODE"))) {
            return false;
        }
        Matcher matcher = DATABASE_NAME.matcher(databaseUrl());
        if (!matcher.matches()
                || !matcher.group(1).matches("newgen_mini_los_(test|demo)_[A-Za-z0-9_]+")) {
            throw new IllegalStateException(
                    "LOANLENS_DEMO_MODE requires a dedicated newgen_mini_los_test_* or _demo_* database.");
        }
        return true;
    }

    public LocalTime dailyUtilityTime() {
        try {
            return LocalTime.parse(value("LOS_UTILITY_DAILY_TIME", "utility.daily.time"));
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Utility daily time must use HH:mm", exception);
        }
    }

    public long corePushPollSeconds() {
        return Long.parseLong(value("LOS_CORE_POLL_SECONDS", "utility.core.poll.seconds"));
    }

    public String outputDirectory() {
        return value("LOS_OUTPUT_DIRECTORY", "output.directory");
    }

    public ProductRules rulesFor(LoanProduct product) {
        String prefix = "rules." + product.name().toLowerCase() + ".";
        return new ProductRules(
                new BigDecimal(requiredProperty(prefix + "minimum.amount")),
                new BigDecimal(requiredProperty(prefix + "maximum.amount")),
                Integer.parseInt(requiredProperty(prefix + "minimum.tenure")),
                Integer.parseInt(requiredProperty(prefix + "maximum.tenure")),
                new BigDecimal(requiredProperty(prefix + "minimum.income")),
                new BigDecimal(requiredProperty(prefix + "annual.rate")));
    }

    private String value(String environmentName, String propertyName) {
        String environmentValue = System.getenv(environmentName);
        return environmentValue == null ? properties.getProperty(propertyName, "").trim() : environmentValue.trim();
    }

    private String requiredProperty(String name) {
        String property = properties.getProperty(name);
        if (property == null || property.isBlank()) {
            throw new IllegalStateException("Missing configuration property: " + name);
        }
        return property.trim();
    }
}

package com.library.config;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Centralized JDBC configuration loader for MySQL.
 * Reads db.properties from the classpath with optional environment variable overrides.
 */
public final class DBConfig {

    private static final Properties PROPS = new Properties();

    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/library_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8";
    private static final String DEFAULT_USER = "root";
    private static final String DEFAULT_PASSWORD = "root";
    private static final String DEFAULT_DRIVER = "com.mysql.cj.jdbc.Driver";

    static {
        try (InputStream in = DBConfig.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (in != null) {
                PROPS.load(in);
            }
        } catch (IOException ignored) {
            // Fall back to defaults / environment variables
        }
    }

    private DBConfig() {
    }

    public static String getUrl() {
        return envOrProp("LIBRARY_DB_URL", "db.url", DEFAULT_URL);
    }

    public static String getUsername() {
        return envOrProp("LIBRARY_DB_USER", "db.username", DEFAULT_USER);
    }

    public static String getPassword() {
        return envOrProp("LIBRARY_DB_PASSWORD", "db.password", DEFAULT_PASSWORD);
    }

    public static String getDriver() {
        return PROPS.getProperty("db.driver", DEFAULT_DRIVER).trim();
    }

    public static BigDecimal getFinePerDay() {
        String raw = PROPS.getProperty("library.fine.per.day", "10.00").trim();
        try {
            return new BigDecimal(raw);
        } catch (NumberFormatException ex) {
            return new BigDecimal("10.00");
        }
    }

    public static int getDefaultLoanDays() {
        String raw = PROPS.getProperty("library.default.loan.days", "14").trim();
        try {
            int days = Integer.parseInt(raw);
            return days > 0 ? days : 14;
        } catch (NumberFormatException ex) {
            return 14;
        }
    }

    public static Connection getConnection() throws SQLException {
        String driver = getDriver();
        try {
            Class.forName(driver);
        } catch (ClassNotFoundException ex) {
            throw new SQLException(
                    "MySQL JDBC Driver not found (" + driver + "). Add mysql-connector-j JAR to WEB-INF/lib or Maven dependencies.",
                    ex);
        }
        return DriverManager.getConnection(getUrl(), getUsername(), getPassword());
    }

    private static String envOrProp(String envKey, String propKey, String fallback) {
        String envVal = System.getenv(envKey);
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }
        String propVal = PROPS.getProperty(propKey);
        return propVal != null ? propVal.trim() : fallback;
    }
}

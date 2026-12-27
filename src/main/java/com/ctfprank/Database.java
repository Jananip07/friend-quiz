package com.ctfprank;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * JDBC connection utility for MySQL 8.0 and TLS-enabled cloud MySQL providers
 * (e.g. TiDB Cloud Starter). Defaults to the separate `ctf_friend_quiz` database.
 */
public final class Database {

    private static final String DEFAULT_HOST = "localhost";
    private static final String DEFAULT_PORT = "3306";
    private static final String DEFAULT_DB = "ctf_friend_quiz";
    private static final String DEFAULT_USER = "root";

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new ExceptionInInitializerError("MySQL JDBC Driver not found on classpath: " + e.getMessage());
        }
    }

    private Database() {
    }

    public static String readSetting(String key) {
        String env = System.getenv(key);
        if (env != null && !env.isEmpty()) {
            return env;
        }
        String prop = System.getProperty(key);
        if (prop != null && !prop.isEmpty()) {
            return prop;
        }
        return null;
    }

    public static String readSettingAllowEmpty(String key) {
        String env = System.getenv(key);
        if (env != null) {
            return env;
        }
        return System.getProperty(key);
    }

    public static String resolvePassword() {
        String pass = readSettingAllowEmpty("CTF_DB_PASSWORD");
        if (pass != null) {
            return pass;
        }
        return readSettingAllowEmpty("MYSQLPASSWORD");
    }

    public static String resolveUser() {
        String user = readSetting("CTF_DB_USER");
        if (user != null) {
            return user;
        }
        String railwayUser = readSetting("MYSQLUSER");
        return railwayUser != null ? railwayUser : DEFAULT_USER;
    }

    public static String resolveJdbcUrl() {
        String explicitUrl = readSetting("CTF_DB_URL");
        if (explicitUrl != null) {
            return explicitUrl;
        }

        String host = firstNonNull(readSetting("CTF_DB_HOST"), readSetting("MYSQLHOST"), DEFAULT_HOST);
        String port = firstNonNull(readSetting("CTF_DB_PORT"), readSetting("MYSQLPORT"), DEFAULT_PORT);
        String dbName = firstNonNull(readSetting("CTF_DB_NAME"), readSetting("MYSQLDATABASE"), DEFAULT_DB);
        String sslMode = readSetting("CTF_DB_SSL_MODE");

        StringBuilder url = new StringBuilder();
        url.append("jdbc:mysql://").append(host).append(':').append(port).append('/').append(dbName);
        url.append("?useUnicode=true")
                .append("&characterEncoding=UTF-8")
                .append("&connectionCollation=utf8mb4_unicode_ci")
                .append("&serverTimezone=UTC");

        if (sslMode != null) {
            url.append("&sslMode=").append(sslMode)
                    .append("&enabledTLSProtocols=TLSv1.2,TLSv1.3");
        } else if (isLocalHost(host)) {
            url.append("&useSSL=false&allowPublicKeyRetrieval=true");
        } else {
            url.append("&sslMode=PREFERRED&enabledTLSProtocols=TLSv1.2,TLSv1.3&allowPublicKeyRetrieval=true");
        }
        return url.toString();
    }

    public static boolean isConfigured() {
        return resolvePassword() != null;
    }

    public static Connection getConnection() throws SQLException {
        String password = resolvePassword();
        if (password == null) {
            throw new SQLException(
                    "Database password is not configured. Set CTF_DB_PASSWORD (or MYSQLPASSWORD) environment variable.");
        }
        return DriverManager.getConnection(resolveJdbcUrl(), resolveUser(), password);
    }

    private static boolean isLocalHost(String host) {
        return "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "::1".equals(host);
    }

    private static String firstNonNull(String first, String second, String fallback) {
        if (first != null) {
            return first;
        }
        return second != null ? second : fallback;
    }
}

package com.datasage.config;

import java.sql.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.HashMap;
import java.util.Properties;

/** Environment settings override the local, gitignored .env file. */
public final class Database {
    private Database() {}
    static Map<String, String> settings(Path file, Map<String, String> environment) throws SQLException {
        Map<String, String> values = new HashMap<>();
        if (Files.exists(file)) {
            try {
                for (String line : Files.readAllLines(file)) {
                    String entry = line.strip();
                    if (entry.isEmpty() || entry.startsWith("#")) continue;
                    if (entry.startsWith("export ")) entry = entry.substring(7).strip();
                    int equals = entry.indexOf('=');
                    if (equals < 1) continue;
                    String key = entry.substring(0, equals).strip();
                    if (!key.matches("(DB_(HOST|PORT|NAME|USER|PASSWORD)|GOOGLE_CLIENT_(ID|SECRET))")) continue;
                    String value = entry.substring(equals + 1).strip();
                    if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                            || (value.startsWith("'") && value.endsWith("'"))))
                        value = value.substring(1, value.length() - 1);
                    values.put(key, value);
                }
            } catch (IOException ex) {
                throw new SQLException("Unable to read local database configuration", "08001");
            }
        }
        values.putAll(environment);
        return values;
    }
    public static Map<String, String> configuration() throws SQLException {
        return settings(Path.of(".env"), System.getenv());
    }
    public static Connection getConnection() throws SQLException {
        Map<String, String> settings = settings(Path.of(".env"), System.getenv());
        String password = settings.get("DB_PASSWORD");
        if (password == null || password.isBlank())
            throw new SQLException("DB_PASSWORD must be configured", "08001");
        String host = settings.getOrDefault("DB_HOST", "127.0.0.1");
        String port = settings.getOrDefault("DB_PORT", "3306");
        String name = settings.getOrDefault("DB_NAME", "datasage");
        if (!host.matches("[A-Za-z0-9.-]+") || !port.matches("[0-9]{1,5}") || !name.matches("[A-Za-z0-9_]+"))
            throw new SQLException("Invalid database configuration", "08001");
        Properties properties = new Properties();
        properties.setProperty("user", settings.getOrDefault("DB_USER", "datasage"));
        properties.setProperty("password", password);
        properties.setProperty("connectTimeout", "5000");
        properties.setProperty("socketTimeout", "10000");
        // Certificate and host verification are mandatory for non-loopback connections.
        properties.setProperty("sslMode", host.equals("127.0.0.1") || host.equals("localhost") ? "disable" : "verify-full");
        return DriverManager.getConnection("jdbc:mariadb://" + host + ":" + port + "/" + name, properties);
    }
}

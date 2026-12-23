package com.datasage.config;

import java.nio.file.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DatabaseTest {
    @TempDir Path directory;
    @Test void loadsLocalSettingsAndEnvironmentOverridesThem() throws Exception {
        Path file = directory.resolve(".env");
        Files.writeString(file, "# local settings\nDB_USER=local_user\nDB_PASSWORD='secret=with#characters'\nexport DB_NAME=datasage\n");
        var settings = Database.settings(file, Map.of("DB_USER", "environment_user"));
        assertEquals("environment_user", settings.get("DB_USER"));
        assertEquals("secret=with#characters", settings.get("DB_PASSWORD"));
        assertEquals("datasage", settings.get("DB_NAME"));
    }
    @Test void missingFileAllowsEnvironmentConfiguration() throws Exception {
        assertEquals("provided", Database.settings(directory.resolve("missing"), Map.of("DB_PASSWORD", "provided")).get("DB_PASSWORD"));
    }
}

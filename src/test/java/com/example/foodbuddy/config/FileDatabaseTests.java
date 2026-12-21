package com.example.foodbuddy.config;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class FileDatabaseTests {
    @TempDir
    Path temporaryDirectory;

    @Test
    void dataPersistsWhenDatabaseIsReopened() throws SQLException {
        String url = "jdbc:h2:file:" + temporaryDirectory.resolve("foodbuddy").toAbsolutePath()
                + ";DATABASE_TO_LOWER=TRUE;DB_CLOSE_ON_EXIT=FALSE;WRITE_DELAY=0";

        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE sample (id INTEGER PRIMARY KEY, name VARCHAR(100))");
            statement.executeUpdate("INSERT INTO sample VALUES (1, 'rice')");
        }

        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT name FROM sample WHERE id = 1")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getString("name")).isEqualTo("rice");
        }
    }
}

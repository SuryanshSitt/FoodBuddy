package com.example.foodbuddy.shared.api;

import java.nio.file.Path;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class FileDatabaseTests {
    @TempDir
    Path temporaryDirectory;

    @Test
    void migrationHistoryPersistsWhenDatabaseIsReopened() {
        String url = "jdbc:h2:file:" + temporaryDirectory.resolve("foodbuddy").toAbsolutePath()
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_ON_EXIT=FALSE";

        Flyway firstStartup = Flyway.configure().dataSource(url, "sa", "").load();
        assertThat(firstStartup.migrate().migrationsExecuted).isPositive();

        Flyway secondStartup = Flyway.configure().dataSource(url, "sa", "").load();
        assertThat(secondStartup.migrate().migrationsExecuted).isZero();
        assertThat(secondStartup.info().applied())
                .anySatisfy(migration -> assertThat(migration.getVersion().getVersion()).isEqualTo("1"));
    }
}

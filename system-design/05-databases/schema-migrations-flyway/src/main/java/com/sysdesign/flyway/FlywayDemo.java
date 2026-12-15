package com.sysdesign.flyway;

import org.flywaydb.core.Flyway;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

/** Walks a database through an expand/contract rename across two releases, then breaks a checksum. */
public class FlywayDemo {

    public static final List<String> SQL_FILES = List.of(
            "V1__create_customer.sql", "V2__seed_customers.sql", "V3__expand_split_name.sql",
            "V4__contract_drop_name.sql", "R__customer_display_view.sql");

    /** What release N (old code) runs. */
    public static final String OLD_APP_QUERY = "SELECT name FROM customer WHERE id = 1";
    /** What release N+1 and later run. */
    public static final String NEW_APP_QUERY = "SELECT first_name, last_name FROM customer WHERE id = 1";

    public static void main(String[] args) throws Exception {
        String url = Migrations.url("demo");
        expand(url);
        contract(url);
        checksum();
    }

    static void expand(String url) throws SQLException {
        header("1. Deploy release N+1: migrate up to V3 (expand). Old and new code both work");
        Flyway flyway = Migrations.flyway(url, "3", Migrations.CLASSPATH);
        System.out.println("migrations executed: " + flyway.migrate().migrationsExecuted);
        Migrations.info(flyway).forEach(System.out::println);
        System.out.println("old app query: " + Migrations.query(url, OLD_APP_QUERY));
        System.out.println("new app query: " + Migrations.query(url, NEW_APP_QUERY));
    }

    static void contract(String url) throws SQLException {
        header("2. Release N+2, once no instance of release N is left: migrate to latest (contract + Java migration)");
        Flyway flyway = Migrations.flyway(url, null, Migrations.CLASSPATH);
        System.out.println("migrations executed: " + flyway.migrate().migrationsExecuted);
        Migrations.info(flyway).forEach(System.out::println);
        System.out.println("new app query: " + Migrations.query(url, NEW_APP_QUERY));
        System.out.println("view         : " + Migrations.query(url, "SELECT display_name, email FROM customer_display ORDER BY id"));
        try {
            Migrations.query(url, OLD_APP_QUERY);
        } catch (SQLException e) {
            System.out.println("old app query: fails -> " + e.getMessage().lines().findFirst().orElse(""));
        }
    }

    /** Copies the SQL migrations to a folder so one can be edited after it has run. */
    public static Path copyMigrations() throws IOException {
        Path dir = Files.createTempDirectory("migrations");
        for (String f : SQL_FILES) {
            try (InputStream in = FlywayDemo.class.getResourceAsStream("/db/migration/" + f)) {
                Files.copy(in, dir.resolve(f));
            }
        }
        return dir;
    }

    /** Returns whether validation passed after V2 was edited post-deployment. */
    public static boolean validateAfterEditingV2(String url) throws IOException {
        Path dir = copyMigrations();
        Flyway flyway = Migrations.flyway(url, null, "filesystem:" + dir);
        flyway.migrate();
        Files.writeString(dir.resolve("V2__seed_customers.sql"),
                "\n-- someone 'fixed' a typo in an applied migration\n", java.nio.file.StandardOpenOption.APPEND);
        return flyway.validateWithResult().validationSuccessful;
    }

    static void checksum() throws IOException {
        header("3. Someone edits V2 after it ran in production");
        boolean ok = validateAfterEditingV2(Migrations.url("checksum"));
        System.out.println("validate: " + (ok ? "passed" : "FAILED, checksum mismatch: the app refuses to start (Spring Boot runs validate on migrate)"));
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}

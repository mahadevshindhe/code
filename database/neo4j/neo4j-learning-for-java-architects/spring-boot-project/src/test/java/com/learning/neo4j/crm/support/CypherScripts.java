package com.learning.neo4j.crm.support;

import org.neo4j.driver.Driver;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** Splits a .cypher file the way cypher-shell does (statement ends with ';' at line end) and runs it. */
public final class CypherScripts {

    /** Repository root, seen from the spring-boot-project module directory Maven runs in. */
    public static final Path REPO_ROOT = Path.of("..").toAbsolutePath().normalize();

    private CypherScripts() {
    }

    public static List<String> statements(Path file) {
        try {
            String withoutComments = Files.readAllLines(file).stream()
                    .filter(line -> !line.strip().startsWith("//"))
                    .collect(Collectors.joining("\n"));
            return Arrays.stream(withoutComments.split(";\\s*(\\n|$)"))
                    .map(String::strip)
                    .filter(s -> !s.isEmpty())
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Auto-commit transactions, so CALL { } IN TRANSACTIONS and schema statements work. */
    public static void run(Driver driver, Path file) {
        try (var session = driver.session()) {
            for (String statement : statements(file)) {
                try {
                    session.run(statement).consume();
                } catch (RuntimeException e) {
                    throw new IllegalStateException(file + " failed at:\n" + statement + "\n-> " + e.getMessage(), e);
                }
            }
        }
    }

    public static void wipe(Driver driver) {
        try (var session = driver.session()) {
            session.run("MATCH (n) DETACH DELETE n").consume();
        }
    }

    public static void loadSeedData(Driver driver) {
        wipe(driver);
        run(driver, REPO_ROOT.resolve("scripts/02-seed-data.cypher"));
    }
}

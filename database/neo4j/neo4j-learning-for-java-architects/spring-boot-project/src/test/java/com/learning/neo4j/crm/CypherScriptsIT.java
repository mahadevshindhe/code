package com.learning.neo4j.crm;

import com.learning.neo4j.crm.support.CypherScripts;
import com.learning.neo4j.crm.support.TestNeo4jConfiguration;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.neo4j.driver.AuthTokens;
import org.neo4j.driver.Driver;
import org.neo4j.driver.GraphDatabase;
import org.testcontainers.containers.Neo4jContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Cypher validation: executes EVERY .cypher file in scripts/, labs/ and use-cases/ against a
 * fresh Neo4j, so the documentation can never contain a broken query. Each file starts from
 * an empty database and must run top to bottom without error.
 */
@Testcontainers(disabledWithoutDocker = true)
class CypherScriptsIT {

    @Container
    static final Neo4jContainer<?> NEO4J = new Neo4jContainer<>(TestNeo4jConfiguration.NEO4J_IMAGE)
            .withCopyFileToContainer(MountableFile.forHostPath(CypherScripts.REPO_ROOT.resolve("import")),
                    "/var/lib/neo4j/import");

    @TestFactory
    Stream<DynamicTest> everyCypherFileExecutes() throws IOException {
        Driver driver = GraphDatabase.driver(NEO4J.getBoltUrl(), AuthTokens.basic("neo4j", NEO4J.getAdminPassword()));
        return Stream.of("scripts", "labs", "use-cases")
                .map(CypherScripts.REPO_ROOT::resolve)
                .flatMap(CypherScriptsIT::cypherFiles)
                .sorted()
                .map(file -> DynamicTest.dynamicTest(CypherScripts.REPO_ROOT.relativize(file).toString(), () -> {
                    resetDatabase(driver);
                    CypherScripts.run(driver, file);
                }))
                .onClose(driver::close);
    }

    private static Stream<Path> cypherFiles(Path dir) {
        try {
            return Files.walk(dir).filter(p -> p.toString().endsWith(".cypher")).toList().stream();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Empty graph AND no leftover schema, so every script proves it is self-contained. */
    private static void resetDatabase(Driver driver) {
        CypherScripts.wipe(driver);
        try (var session = driver.session()) {
            session.run("SHOW CONSTRAINTS YIELD name").list(r -> r.get("name").asString())
                    .forEach(name -> session.run("DROP CONSTRAINT " + name).consume());
            session.run("SHOW INDEXES YIELD name, type WHERE type <> 'LOOKUP'").list(r -> r.get("name").asString())
                    .forEach(name -> session.run("DROP INDEX " + name).consume());
        }
    }
}

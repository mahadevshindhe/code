package com.learning.neo4j.crm.usecases;

import com.learning.neo4j.crm.support.CypherScripts;
import com.learning.neo4j.crm.support.TestNeo4jConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.neo4j.driver.Driver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs every use-case dataset and checks the documented expected output. */
@SpringBootTest
@Import(TestNeo4jConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class UseCaseQueryServiceIT {

    @Autowired
    UseCaseQueryService queries;

    @Autowired
    Driver driver;

    @BeforeEach
    void load() {
        CypherScripts.wipe(driver);
        for (String useCase : List.of("fraud-detection", "identity-and-access-management", "dependency-analysis",
                "knowledge-graph", "supply-chain")) {
            CypherScripts.run(driver, CypherScripts.REPO_ROOT.resolve("use-cases/" + useCase + "/dataset.cypher"));
        }
    }

    @Test
    void fraudRingLinksSharedDevicesAndAccounts() {
        var links = queries.fraudRings();
        assertThat(links).extracting(m -> m.get("person") + "-" + m.get("linkedTo"))
                .contains("Ivan-Judy", "Ivan-Mallory", "Judy-Mallory")
                .doesNotContain("Grace-Heidi");
    }

    @Test
    void iamResolvesNestedGroups() {
        var permissions = queries.permissions("u-carol");
        assertThat(permissions).extracting(m -> m.get("action") + ":" + m.get("resource"))
                .contains("read:payroll-db", "write:payroll-db", "read:wiki");
    }

    @Test
    void dependencyImpactIsTransitive() {
        var impact = queries.dependencyImpact("log4j-core");
        assertThat(impact).extracting(m -> m.get("component"))
                .contains("payment-service", "checkout-api", "web-shop");
        assertThat(impact).filteredOn(m -> m.get("component").equals("web-shop"))
                .extracting(m -> ((Number) m.get("hops")).intValue()).containsExactly(3);
    }

    @Test
    void relatedDocumentsRankedBySharedConcepts() {
        var related = List.copyOf(queries.relatedDocuments("doc-1"));
        assertThat(related).isNotEmpty();
        assertThat(related.getFirst()).containsEntry("documentId", "doc-2");
    }

    @Test
    void supplierOutageImpact() {
        var impact = queries.supplierImpact("sup-chips");
        assertThat(impact).extracting(m -> m.get("finishedGood")).containsExactly("Drone X1", "Smart Watch S2");
        assertThat(impact).extracting(m -> m.get("warehouses")).first().isEqualTo(List.of("Rotterdam DC"));
    }
}

package com.learning.neo4j.crm.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.learning.neo4j.crm.support.CypherScripts;
import com.learning.neo4j.crm.support.TestNeo4jConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.neo4j.driver.Driver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Full stack: HTTP -> controller -> service -> SDN/Neo4jClient -> Neo4j (Testcontainers).
 * The expected values are the ones documented in docs and the Postman collection.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestNeo4jConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class CustomerApiIT {

    @Autowired
    TestRestTemplate http;

    @Autowired
    Driver driver;

    @BeforeEach
    void seed() {
        CypherScripts.loadSeedData(driver);
    }

    @Test
    void customerCrudLifecycle() {
        var request = Map.of("name", "Zoe", "email", "zoe@example.com",
                "address", Map.of("street", "1 High St", "city", "Leeds", "country", "UK"));
        var created = http.postForEntity("/api/customers", request, JsonNode.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String id = created.getBody().get("id").asText();

        var update = Map.of("name", "Zoe Q", "email", "zoe@example.com",
                "address", Map.of("street", "2 High St", "city", "York", "country", "UK"));
        http.put("/api/customers/" + id, update);
        JsonNode fetched = http.getForObject("/api/customers/" + id, JsonNode.class);
        assertThat(fetched.get("name").asText()).isEqualTo("Zoe Q");
        assertThat(fetched.at("/address/city").asText()).isEqualTo("York");

        http.delete("/api/customers/" + id);
        assertThat(http.getForEntity("/api/customers/" + id, String.class).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void duplicateEmailIsConflict() {
        var duplicate = Map.of("name", "Other Alice", "email", "alice@example.com");
        assertThat(http.postForEntity("/api/customers", duplicate, String.class).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void updatingSeededCustomerWorksWithVersioning() {
        http.put("/api/customers/c1", Map.of("name", "Alice", "email", "alice@example.org"));
        assertThat(http.getForObject("/api/customers/c1", JsonNode.class).get("email").asText())
                .isEqualTo("alice@example.org");
    }

    @Test
    void networkReturnsShortestDistance() {
        JsonNode network = http.getForObject("/api/customers/c1/network?depth=2", JsonNode.class);
        assertThat(network.findValuesAsText("name")).containsExactly("Bob", "Carol", "Dave");
        assertThat(network.findValuesAsText("distance")).containsExactly("1", "1", "2");
    }

    @Test
    void recommendationsUseCoPurchases() {
        JsonNode recs = http.getForObject("/api/customers/c1/recommendations", JsonNode.class);
        assertThat(recs.findValuesAsText("name")).containsExactly("Clean Architecture", "Headphones");
        assertThat(recs.findValuesAsText("score")).containsExactly("2", "1");
    }

    @Test
    void friendsAndCommonFriends() {
        assertThat(http.getForObject("/api/customers/c1/friends", JsonNode.class).findValuesAsText("name"))
                .containsExactly("Bob", "Carol");
        assertThat(http.getForObject("/api/customers/c1/common-friends?otherId=c4", JsonNode.class)
                .findValuesAsText("name")).containsExactly("Bob", "Carol");
    }

    @Test
    void productRelatedAndOrderPlacement() {
        assertThat(http.getForObject("/api/products/p1/related", JsonNode.class).findValuesAsText("name"))
                .containsExactly("Graph Databases", "Headphones");

        var order = Map.of("customerId", "c6", "items", List.of(
                Map.of("productId", "p1", "quantity", 1), Map.of("productId", "p6", "quantity", 2)));
        var placed = http.postForEntity("/api/orders", order, JsonNode.class);
        assertThat(placed.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(placed.getBody().get("total").asDouble()).isEqualTo(1260.0);
    }

    @Test
    void orderWithUnknownProductRollsBackCompletely() {
        var order = Map.of("customerId", "c6", "items", List.of(
                Map.of("productId", "p1", "quantity", 1), Map.of("productId", "nope", "quantity", 1)));
        assertThat(http.postForEntity("/api/orders", order, String.class).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        try (var session = driver.session()) {
            long frankOrders = session.run("MATCH (:Customer {id:'c6'})-[:PLACED]->(o) RETURN count(o) AS n")
                    .single().get("n").asLong();
            assertThat(frankOrders).isZero();
        }
    }

    @Test
    void createProductCreatesCategoryOnce() {
        var product = Map.of("sku", "SKU-KINDLE", "name", "E-Reader", "price", 99.0, "category", "Electronics");
        var created = http.postForEntity("/api/products", product, JsonNode.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().get("category").asText()).isEqualTo("Electronics");

        try (var session = driver.session()) {
            assertThat(session.run("MATCH (c:Category {name:'Electronics'}) RETURN count(c) AS n")
                    .single().get("n").asLong()).isEqualTo(1);
        }
    }
}

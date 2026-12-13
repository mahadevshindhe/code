package com.learning.neo4j.crm.repository;

import com.learning.neo4j.crm.domain.Customer;
import com.learning.neo4j.crm.support.CypherScripts;
import com.learning.neo4j.crm.support.TestNeo4jConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.neo4j.driver.Driver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.neo4j.DataNeo4jTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Repository slice against a real Neo4j (Testcontainers). Verifies the custom @Query Cypher
 * and the entity mapping. Skipped automatically when Docker is not running.
 * Note: @DataNeo4jTest wraps each test in a transaction that is rolled back.
 */
@DataNeo4jTest
@Import(TestNeo4jConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class CustomerRepositoryIT {

    @Autowired
    CustomerRepository repository;

    @Autowired
    Driver driver;

    @BeforeEach
    void seed() {
        CypherScripts.loadSeedData(driver);
    }

    @Test
    void derivedQueryFindsByEmail() {
        assertThat(repository.findByEmail("alice@example.com")).map(Customer::getName).hasValue("Alice");
    }

    @Test
    void findFriendsIgnoresStoredDirectionAndMapsAddress() {
        var friends = repository.findFriends("c4");  // Dave: Bob, Carol (incoming) and Eve (outgoing)

        assertThat(friends).extracting(Customer::getName).containsExactly("Bob", "Carol", "Eve");
        assertThat(friends.getFirst().getAddress().getCity()).isEqualTo("London");
    }

    @Test
    void commonFriends() {
        assertThat(repository.findCommonFriends("c1", "c4")).extracting(Customer::getName)
                .containsExactly("Bob", "Carol");
    }

    @Test
    void linkFriendsIsIdempotentAndReportsMissingNodes() {
        assertThat(repository.linkFriends("c1", "c6")).isEqualTo(1);
        assertThat(repository.linkFriends("c6", "c1")).isEqualTo(1);
        assertThat(repository.findFriends("c6")).extracting(Customer::getName).containsExactly("Alice", "Eve");
        assertThat(repository.linkFriends("c1", "missing")).isZero();
    }

    @Test
    void savingCustomerKeepsUnmappedRelationships() {
        Customer alice = repository.findById("c1").orElseThrow();
        alice.rename("Alice Smith", alice.getEmail());
        repository.save(alice);

        assertThat(repository.findFriends("c1")).hasSize(2);  // FRIEND_OF untouched by SDN
    }
}

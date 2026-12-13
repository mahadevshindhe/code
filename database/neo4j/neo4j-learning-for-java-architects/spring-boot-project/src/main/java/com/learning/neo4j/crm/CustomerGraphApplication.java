package com.learning.neo4j.crm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Customer Relationship Graph Service.
 * <p>
 * Spring Boot auto-configures the Neo4j Java Driver (spring.neo4j.*), the Neo4jClient,
 * Neo4jTemplate, Neo4jTransactionManager and the Spring Data Neo4j repositories.
 */
@SpringBootApplication
public class CustomerGraphApplication {

    public static void main(String[] args) {
        SpringApplication.run(CustomerGraphApplication.class, args);
    }
}

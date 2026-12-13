package com.learning.neo4j.crm.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.Neo4jContainer;

/**
 * One Neo4j container per Spring test context. Spring caches the context, so all test
 * classes with the same configuration share one container. @ServiceConnection wires
 * spring.neo4j.uri / authentication to the container automatically.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestNeo4jConfiguration {

    public static final String NEO4J_IMAGE = "neo4j:5.26-community";

    @Bean
    @ServiceConnection
    Neo4jContainer<?> neo4jContainer() {
        return new Neo4jContainer<>(NEO4J_IMAGE);
    }
}

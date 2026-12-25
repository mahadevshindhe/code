package com.example.gateway.gateway;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Skipped when Docker is not available. */
@Testcontainers(disabledWithoutDocker = true)
class RedisQuotaTest extends AbstractQuotaTest {

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> redis = new GenericContainer<>("redis:8.12.2-alpine").withExposedPorts(6379);
}

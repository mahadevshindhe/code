package com.example.reactivecommerce;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.example.reactivecommerce.simulator.PartnerSimulator;
import com.redis.testcontainers.RedisContainer;

import reactor.netty.DisposableServer;

/**
 * Real infrastructure for integration tests. {@code @ServiceConnection} makes Spring Boot derive
 * the R2DBC, Flyway (JDBC), MongoDB, Redis and Kafka connection details from the running
 * containers, so no URLs or credentials appear in test config.
 *
 * <p>Image tags match compose.yaml; keep the two in sync. The Spring test-context cache shares
 * one set of containers across every IT that imports this class with the same configuration.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    /*
     * Every IT imports this class, and failsafe runs them in one JVM, so this guards the whole running
     * app: Netty event loops, R2DBC, Kafka listener continuations and the saga. A blocking call on a
     * non-blocking thread throws BlockingOperationError and fails the test (ADR-009).
     */
    static {
        // install(...) loads the ServiceLoader integrations (Reactor's marks parallel() and event loops as
        // non-blocking). builder().install() does NOT: it silently checks nothing. The canary in ApplicationIT guards this.
        reactor.blockhound.BlockHound.install(builder -> builder
                // One-time lazy initialisation inside libraries, found by this guard. Both depend on timing
                // (first use, or a lock race), so a single clean run proves little: keep the guard on.
                // 1. Hibernate Validator reads its message bundle from the jar on the first violation, then caches it.
                .allowBlockingCallsInside("org.hibernate.validator.resourceloading.PlatformResourceBundleLocator", "loadBundle")
                // 2. Prometheus and OTLP exemplars resolve the tracer through a locked lazy supplier; it parks only on a
                //    first-use race. Under BlockHound this once failed a Mongo index creation at startup.
                .allowBlockingCallsInside(
                        "org.springframework.boot.micrometer.tracing.autoconfigure.prometheus.PrometheusExemplarsAutoConfiguration$LazyTracingSpanContext",
                        "currentSpan")
                .allowBlockingCallsInside(
                        "org.springframework.boot.micrometer.tracing.autoconfigure.otlp.OtlpExemplarsAutoConfiguration$LazyTracingExemplarContextProvider",
                        "getExemplarContext")
                // 3. The Mongo driver's Netty stream takes a short internal lock in its read/close callback; seen
                //    contended once, while connections closed at JVM shutdown.
                .allowBlockingCallsInside("com.mongodb.internal.connection.netty.NettyStream", "handleReadResponse")
                // 4. Jackson builds a type's deserializer once, under a lock. Found by the Stage 9 race tests: N identical
                //    first requests contend for it (a microsecond park in production, a 500 under BlockHound).
                .allowBlockingCallsInside("tools.jackson.databind.deser.DeserializerCache", "_createAndCacheValueDeserializer")
                // 5. Hibernate Validator caches a type's constraint metadata on first validation, in a segment-locked map.
                .allowBlockingCallsInside("org.hibernate.validator.internal.metadata.BeanMetaDataManagerImpl", "getBeanMetaData"));
    }

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18.7-alpine");
    }

    @Bean
    @ServiceConnection
    MongoDBContainer mongo() {
        return new MongoDBContainer("mongo:8.0.38").withReplicaSet(); // change streams need a replica set (not the 2.x default)
    }

    @Bean
    @ServiceConnection
    RedisContainer redis() {
        return new RedisContainer("redis:8.12.0-alpine");
    }

    @Bean
    @ServiceConnection
    KafkaContainer kafka() {
        return new KafkaContainer("apache/kafka:4.4.0");
    }

    /** Fake partners on a free port; every partner base URL is pointed at it. */
    @Bean(destroyMethod = "disposeNow")
    DisposableServer partnerSimulator() {
        return PartnerSimulator.start(0);
    }

    @Bean
    DynamicPropertyRegistrar partnerEndpoints(DisposableServer partnerSimulator) {
        String root = "http://127.0.0.1:" + partnerSimulator.port();
        return registry -> {
            registry.add("partners.endpoints.warehouse.base-url", () -> root + "/warehouse");
            registry.add("partners.endpoints.carriers.base-url", () -> root + "/carriers");
            registry.add("partners.endpoints.catalog-feed.base-url", () -> root + "/catalog");
            registry.add("partners.endpoints.payment.base-url", () -> root + "/payments");
        };
    }
}

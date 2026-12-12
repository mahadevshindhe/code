package com.example.micrometer.config;

import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.observation.ObservationPredicate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;

/**
 * Platform-level guard rails. Spring Boot applies every {@link MeterFilter} and
 * {@link ObservationPredicate} bean to the auto-configured registries.
 * Common tags (application, region) live in application.yml under management.metrics.tags.
 */
@Configuration(proxyBeanMethods = false)
class MetricsConfig {

    /** Cardinality circuit breaker: after 10 distinct "channel" values, further orders.* meters are dropped. */
    @Bean
    MeterFilter orderChannelCardinalityLimit() {
        return MeterFilter.maximumAllowableTags("orders", "channel", 10, MeterFilter.deny());
    }

    /** Cost control: drop a meter family nobody dashboards. */
    @Bean
    MeterFilter denyJitCompilationMetrics() {
        return MeterFilter.denyNameStartsWith("jvm.compilation");
    }

    /** Keep health checks and Prometheus scrapes out of http.server.requests and out of traces. */
    @Bean
    ObservationPredicate ignoreActuatorRequests() {
        return (name, context) -> !(context instanceof ServerRequestObservationContext server
                && server.getCarrier().getRequestURI().startsWith("/actuator"));
    }
}

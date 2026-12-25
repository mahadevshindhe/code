package com.example.gateway.gateway;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

@AutoConfigureTracing
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0", "management.tracing.export.otlp.enabled=false"})
class TracePropagationTest {

    static final String EXTERNAL_TRACE = "4bf92f3577b34da6a3ce929d0e0e4736";
    static final WireMockServer orders = new WireMockServer(options().dynamicPort());
    static final List<SpanData> spans = new CopyOnWriteArrayList<>();

    @LocalServerPort
    int port;

    @Autowired
    SdkTracerProvider tracerProvider;

    WebTestClient client;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        orders.start();
        orders.stubFor(get("/orders/1001").willReturn(okJson("{}")));
        registry.add("ORDER_SERVICE_URL", orders::baseUrl);
    }

    @AfterAll
    static void stop() {
        orders.stop();
    }

    @BeforeEach
    void setUp() {
        orders.resetRequests();
        spans.clear();
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void forwardsItsOwnTraceAndNotTheExternalOne() {
        call("00-" + EXTERNAL_TRACE + "-00f067aa0ba902b7-01");
        assertThat(forwardedTraceId()).hasSize(32).isNotEqualTo(EXTERNAL_TRACE);
    }

    @Test
    void ignoresAnInvalidTraceparent() {
        call("not-a-traceparent");
        assertThat(forwardedTraceId()).hasSize(32);
    }

    @Test
    void spansAreSearchableByCorrelationIdAndContainNoCredentials() {
        call("ignored");
        tracerProvider.forceFlush().join(5, SECONDS);

        assertThat(spans).isNotEmpty()
                .anySatisfy(span -> assertThat(span.getAttributes().get(AttributeKey.stringKey("correlation.id")))
                        .isEqualTo("demo-12345678"))
                .allSatisfy(span -> assertThat(span.getTraceId()).isEqualTo(forwardedTraceId()))
                .allSatisfy(span -> assertThat(span.toString()).doesNotContain("secret-token"));
    }

    private void call(String traceparent) {
        client.get().uri("/api/v1/orders/1001")
                .header("traceparent", traceparent)
                .header("X-Correlation-Id", "demo-12345678")
                .header("Authorization", "Bearer secret-token").exchange().expectStatus().isOk();
    }

    private static String forwardedTraceId() {
        return orders.findAll(getRequestedFor(urlEqualTo("/orders/1001"))).getFirst()
                .getHeader("traceparent").split("-")[1];
    }

    @TestConfiguration
    static class Exporter {

        @Bean
        SpanExporter collectingExporter() {
            return new SpanExporter() {
                @Override
                public CompletableResultCode export(Collection<SpanData> batch) {
                    spans.addAll(batch);
                    return CompletableResultCode.ofSuccess();
                }

                @Override
                public CompletableResultCode flush() {
                    return CompletableResultCode.ofSuccess();
                }

                @Override
                public CompletableResultCode shutdown() {
                    return CompletableResultCode.ofSuccess();
                }
            };
        }
    }
}

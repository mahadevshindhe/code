package com.example.gateway.gateway;

import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0", "spring.test.metrics.export=true"})
class ObservabilityTest {

    private static final Logger log = LoggerFactory.getLogger(ObservabilityTest.class);

    static final WireMockServer orders = new WireMockServer(options().dynamicPort());

    @LocalServerPort
    int port;

    @LocalManagementPort
    int managementPort;

    WebTestClient client;

    @DynamicPropertySource
    static void urls(DynamicPropertyRegistry registry) {
        orders.start();
        orders.stubFor(get(urlPathMatching("/orders/.*")).willReturn(okJson("{}")));
        registry.add("ORDER_SERVICE_URL", orders::baseUrl);
        registry.add("PAYMENT_SERVICE_URL", () -> "http://localhost:1");
    }

    @AfterAll
    static void stop() {
        orders.stop();
    }

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void writesOneStructuredLinePerRequest(CapturedOutput output) {
        client.get().uri("/api/v1/orders/1001?email=a@example.com").header("X-Correlation-Id", "demo-access-1")
                .header("Authorization", "Bearer secret-token").exchange().expectStatus().isOk();

        List<JsonNode> lines = linesWith(output, "demo-access-1");
        assertThat(lines).hasSize(1);
        assertThat(lines.getFirst().path("message").asString()).isEqualTo("request completed");
        assertThat(field(lines.getFirst(), "route.id").asString()).isEqualTo("orders");
        assertThat(field(lines.getFirst(), "http.response.status_code").asInt()).isEqualTo(200);
        assertThat(output.getAll()).doesNotContain("secret-token").doesNotContain("a@example.com");
    }

    @Test
    void gatewayErrorsCarryTheCorrelationIdAndAreCountedSeparately(CapturedOutput output) {
        client.post().uri("/api/v1/payments").header("X-Correlation-Id", "demo-error-1").exchange()
                .expectStatus().isEqualTo(503);

        assertThat(linesWith(output, "demo-error-1")).hasSize(2); // error and access line
        assertThat(prometheus()).contains("gateway_errors_total{routeId=\"payments\",status=\"503\"} 1.0")
                .containsPattern("spring_cloud_gateway_requests_seconds_count\\{[^}]*httpStatusCode=\"503\"[^}]*routeId=\"payments\"");
    }

    @Test
    void correlationIdSurvivesAThreadChange() {
        String seen = Mono.fromSupplier(() -> MDC.get(LoggingContext.MDC_KEY))
                .subscribeOn(Schedulers.boundedElastic())
                .publishOn(Schedulers.parallel())
                .filter(id -> id.equals(MDC.get(LoggingContext.MDC_KEY)))
                .contextWrite(context -> context.put(CorrelationIdFilter.ATTRIBUTE, "demo-thread-1"))
                .block(Duration.ofSeconds(5));
        assertThat(seen).isEqualTo("demo-thread-1");
    }

    @Test
    void secretsAreMaskedEvenIfSomebodyLogsThem(CapturedOutput output) {
        log.warn("Rejected Bearer abc.def.ghi with card 4111 1111 1111 1111");
        assertThat(output.getAll()).contains("Rejected *** with card ***").doesNotContain("abc.def").doesNotContain("4111");
    }

    @Test
    void metricsAreOnlyOnTheManagementPort() {
        client.get().uri("/actuator/prometheus").exchange().expectStatus().isNotFound();
        assertThat(prometheus()).contains("# TYPE");
    }

    @Test
    void differentPathsDoNotCreateNewSeries() {
        client.get().uri("/api/v1/orders/first").exchange().expectStatus().isOk();
        long before = requestSeries();
        IntStream.range(0, 200).forEach(i -> client.get().uri("/api/v1/orders/" + i).exchange());
        assertThat(requestSeries()).isEqualTo(before);
    }

    private long requestSeries() {
        return prometheus().lines().filter(line -> line.startsWith("spring_cloud_gateway_requests_seconds_count"))
                .filter(line -> line.contains("routeId=\"orders\"")).count();
    }

    private String prometheus() {
        return WebTestClient.bindToServer().baseUrl("http://localhost:" + managementPort)
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(4 * 1024 * 1024)).build()
                .get().uri("/actuator/prometheus").exchange().expectStatus().isOk()
                .returnResult(String.class).getResponseBody().reduce("", (all, line) -> all + line + "\n").block();
    }

    private static List<JsonNode> linesWith(CapturedOutput output, String text) {
        JsonMapper json = JsonMapper.shared();
        return output.getAll().lines().filter(line -> line.startsWith("{") && line.contains(text)).map(json::readTree).toList();
    }

    /** The ECS format nests dotted names: "route.id" becomes {"route":{"id":...}}. */
    private static JsonNode field(JsonNode node, String dotted) {
        for (String part : dotted.split("\\.")) {
            node = node.path(part);
        }
        return node;
    }
}

package com.example.gateway.advanced;

import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.client.ReactorNettyWebSocketClient;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayAdvancedApplicationTests extends UpstreamTest {

    @LocalManagementPort
    int managementPort;

    WebTestClient.ResponseSpec post(String path, String host, String body) {
        return client.post().uri(path).header("Host", host).bodyValue(body).exchange();
    }

    @Test
    void yamlRouteAppliesDefaultFiltersAndLoadBalances() {
        client.get().uri("/get").exchange()
            .expectStatus().isOk()
            .expectHeader().valueEquals("X-Response-Default-Foo", "Default-Bar")
            .expectBody().jsonPath("$.uri").isEqualTo("/httpbin/get");
    }

    @Test
    void hostAndPathPredicate() {
        client.get().uri("/anything/png").header("Host", "www.abc.org").exchange()
            .expectStatus().isOk()
            .expectHeader().valueEquals("X-TestHeader", "foobar")
            .expectHeader().doesNotExist("X-Response-Default-Foo");
    }

    @Test
    void pathRouteAddsHeader() {
        client.get().uri("/image/webp").exchange()
            .expectStatus().isOk()
            .expectHeader().valueEquals("X-AnotherHeader", "baz");
    }

    @Test
    void readBodyPredicateMatches() {
        post("/post", "www.readbody.org", "hi")
            .expectStatus().isOk()
            .expectHeader().valueEquals("X-TestHeader", "read_body_pred")
            .expectBody().jsonPath("$.data").isEqualTo("hi");
    }

    @Test
    void readBodyPredicateFallsThroughToCatchAll() {
        post("/post", "www.readbody.org", "bye")
            .expectStatus().isOk()
            .expectHeader().doesNotExist("X-TestHeader")
            .expectBody().jsonPath("$.data").isEqualTo("bye");
    }

    @Test
    void rewritesRequestBodyToString() {
        post("/post", "www.rewriterequestupper.org", "hello")
            .expectStatus().isOk()
            .expectHeader().valueEquals("X-TestHeader", "rewrite_request_upper")
            .expectBody().jsonPath("$.data").isEqualTo("HELLOHELLO");
    }

    @Test
    void rewritesRequestBodyToObject() {
        post("/post", "www.rewriterequestobj.org", "hello")
            .expectStatus().isOk()
            .expectHeader().valueEquals("X-TestHeader", "rewrite_request")
            .expectBody().jsonPath("$.data").isEqualTo("{\"message\":\"HELLO\"}");
    }

    @Test
    void rewritesResponseBody() {
        post("/post", "www.rewriteresponseupper.org", "hello")
            .expectStatus().isOk()
            .expectHeader().valueEquals("X-TestHeader", "rewrite_response_upper")
            .expectBody().jsonPath("$.DATA").isEqualTo("HELLO");
    }

    @Test
    void replacesEmptyResponseBody() {
        post("/post/empty", "www.rewriteemptyresponse.org", "")
            .expectStatus().isOk()
            .expectHeader().valueEquals("X-TestHeader", "rewrite_empty_response")
            .expectBody(String.class).isEqualTo("emptybody");
    }

    @Test
    void failSupplierOnlyFailsOnEmptyBody() {
        post("/post", "www.rewriteresponsewithfailsupplier.org", "hello")
            .expectStatus().isOk()
            .expectHeader().valueEquals("X-TestHeader", "rewrite_response_fail_supplier")
            .expectBody().jsonPath("$.DATA").isEqualTo("HELLO");
        post("/post/empty", "www.rewriteresponsewithfailsupplier.org", "")
            .expectStatus().is5xxServerError();
    }

    @Test
    void rewritesJsonResponseToPlainText() {
        post("/post", "www.rewriteresponseobj.org", "hello")
            .expectStatus().isOk()
            .expectHeader().contentTypeCompatibleWith(MediaType.TEXT_PLAIN)
            .expectHeader().valueEquals("X-TestHeader", "rewrite_response_obj")
            .expectBody(String.class).isEqualTo("hello");
    }

    @Test
    void throttleRejectsSecondRequest() {
        client.get().uri("/get").header("Host", "www.throttle.org").exchange().expectStatus().isOk();
        client.get().uri("/get").header("Host", "www.throttle.org").exchange()
            .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void localEndpointIsNotProxied() {
        client.get().uri("/testfun").exchange()
            .expectStatus().isOk()
            .expectBody(String.class).isEqualTo("hello");
    }

    @Test
    void webSocketRoute() {
        AtomicReference<String> reply = new AtomicReference<>();
        new ReactorNettyWebSocketClient()
            .execute(URI.create("ws://localhost:" + port + "/echo"),
                    session -> session.send(Mono.just(session.textMessage("hello")))
                        .then(session.receive().next().map(WebSocketMessage::getPayloadAsText)
                            .doOnNext(reply::set).then()))
            .block(Duration.ofSeconds(10));
        assertThat(reply).hasValue("hello");
    }

    @Test
    void actuatorIsOnManagementPort() {
        client.get().uri("http://localhost:" + managementPort + "/actuator/gateway/routes").exchange()
            .expectStatus().isOk()
            .expectBody().jsonPath("$[?(@.route_id == 'throttle')]").exists();
    }

    @Test
    void recordsGatewayMetrics() {
        client.get().uri("/get").exchange().expectStatus().isOk();
        client.get().uri("http://localhost:" + managementPort + "/actuator/metrics/spring.cloud.gateway.requests")
            .exchange()
            .expectStatus().isOk()
            .expectBody().jsonPath("$.name").isEqualTo("spring.cloud.gateway.requests");
    }

}

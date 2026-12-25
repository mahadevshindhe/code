package com.example.gateway.advanced;

import java.time.Duration;

import com.example.httpbin.HttpBinServer;
import org.junit.jupiter.api.BeforeEach;
import reactor.netty.DisposableServer;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/** Boots the gateway on random ports in front of a local httpbin, shared until the JVM exits. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "management.server.port=0")
abstract class UpstreamTest {

    static final DisposableServer upstream = HttpBinServer.start(0);

    @LocalServerPort
    int port;

    WebTestClient client;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances.httpbin[0].uri",
                () -> "http://localhost:" + upstream.port());
        registry.add("websocket.uri", () -> "ws://localhost:" + upstream.port());
    }

    @BeforeEach
    void createClient() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
            .responseTimeout(Duration.ofSeconds(10)).build();
    }

}

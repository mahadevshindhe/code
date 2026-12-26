package com.sysdesign.urlshortener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "spring.data.redis.port=1") // nothing listens there
@AutoConfigureMockMvc
@Testcontainers
class RedisDownTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7-alpine");

    @Autowired MockMvcTester mvc;
    @Autowired ClickCounter clicks;

    @Test
    void linksStillWork() {
        assertThat(mvc.post().uri("/api/links").contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"https://example.com/\",\"alias\":\"noredis\"}")).hasStatus(201);
        assertThat(mvc.get().uri("/noredis")).hasStatus(302).hasHeader("Location", "https://example.com/");
        assertThatCode(clicks::flush).doesNotThrowAnyException();
    }
}

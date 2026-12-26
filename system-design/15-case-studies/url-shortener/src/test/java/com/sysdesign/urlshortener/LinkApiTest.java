package com.sysdesign.urlshortener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.doThrow;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "app.click-flush-ms=3600000") // tests flush by hand
@AutoConfigureMockMvc
@Testcontainers
class LinkApiTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7-alpine");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redisServer = new GenericContainer<>("redis:8.12.0-alpine").withExposedPorts(6379);

    @Autowired MockMvcTester mvc;
    @Autowired JdbcClient jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired ClickCounter clicks;
    @Autowired ShortCodes codes;
    @MockitoSpyBean LinkRepository repository;

    @Test
    void createsALinkThatRedirects() {
        MvcTestResult created = create("{\"url\":\"https://example.com/a?b=c\"}");
        assertThat(created).hasStatus(201).bodyJson().extractingPath("$.code").asString().matches("[0-9A-Za-z]{7}");

        String code = jdbc.sql("SELECT code FROM links WHERE long_url = 'https://example.com/a?b=c'")
                .query(String.class).single();
        assertThat(created).bodyJson().extractingPath("$.shortUrl").isEqualTo("http://localhost:8080/" + code);
        assertRedirects(code, "https://example.com/a?b=c");
    }

    @Test
    void servesRepeatVisitsFromTheCache() {
        create("{\"url\":\"https://example.com/cached\",\"alias\":\"cached\"}");
        assertRedirects("cached", "https://example.com/cached");
        jdbc.sql("DELETE FROM links WHERE code = 'cached'").update();
        assertRedirects("cached", "https://example.com/cached");
    }

    @Test
    void refusesATakenAliasAndKeepsTheFirstLink() {
        assertThat(create("{\"url\":\"https://example.com/1\",\"alias\":\"taken\"}")).hasStatus(201);
        assertThat(create("{\"url\":\"https://example.com/2\",\"alias\":\"taken\"}")).hasStatus(409);
        assertRedirects("taken", "https://example.com/1");
    }

    @Test
    void skipsAGeneratedCodeAlreadyUsedAsAnAlias() {
        String nextCode = codes.encode(repository.nextId() + 1);
        create("{\"url\":\"https://example.com/alias\",\"alias\":\"" + nextCode + "\"}");
        assertThat(create("{\"url\":\"https://example.com/generated\"}")).hasStatus(201)
                .bodyJson().extractingPath("$.code").isNotEqualTo(nextCode);
        assertRedirects(nextCode, "https://example.com/alias");
    }

    @Test
    void unknownLinksAre404AndExpiredLinksAre410() {
        assertThat(mvc.get().uri("/missing")).hasStatus(404);
        assertThat(mvc.get().uri("/api/links/missing")).hasStatus(404);

        create("{\"url\":\"https://example.com/old\",\"alias\":\"expired\",\"expiresInDays\":1}");
        jdbc.sql("UPDATE links SET expires_at = now() - interval '1 second' WHERE code = 'expired'").update();
        assertThat(mvc.get().uri("/expired")).hasStatus(410);
    }

    @Test
    void cacheEntryDoesNotOutliveTheLink() {
        create("{\"url\":\"https://example.com/soon\",\"alias\":\"soon\",\"expiresInDays\":1}");
        jdbc.sql("UPDATE links SET expires_at = now() + interval '60 seconds' WHERE code = 'soon'").update();
        assertRedirects("soon", "https://example.com/soon");
        assertThat(redis.getExpire("url:soon", TimeUnit.SECONDS)).isBetween(1L, 60L);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"url\":\"javascript:alert(1)\"}",
            "{\"url\":\"ftp://example.com/file\"}",
            "{\"url\":\"example.com\"}",
            "{\"url\":\"https://\"}",
            "{\"url\":\"https://example.com/\\r\\nSet-Cookie: a=b\"}",
            "{\"url\":\"https://example.com\",\"alias\":\"abc\"}",
            "{\"url\":\"https://example.com\",\"alias\":\"has space\"}",
            "{\"url\":\"https://example.com\",\"alias\":\"error\"}",
            "{\"url\":\"https://example.com\",\"expiresInDays\":0}",
            "not json"})
    void refusesInvalidInput(String body) {
        assertThat(create(body)).hasStatus(400);
    }

    @Test
    void refusesOverlongUrls() {
        assertThat(create("{\"url\":\"https://example.com/" + "a".repeat(2048) + "\"}")).hasStatus(400);
    }

    @Test
    void countsClicksOnceAndKeepsThemWhenTheDatabaseFails() {
        create("{\"url\":\"https://example.com/clicks\",\"alias\":\"clicks\"}");
        for (int i = 0; i < 3; i++) {
            assertRedirects("clicks", "https://example.com/clicks");
        }

        doThrow(new DataAccessResourceFailureException("down")).doCallRealMethod()
                .when(repository).addClicks(anyMap());
        assertThatThrownBy(clicks::flush).hasMessage("down");
        assertClicks(0);

        clicks.flush();
        assertClicks(3);
        clicks.flush();
        assertClicks(3);
    }

    @Test
    void servesTheFrontend() {
        assertThat(mvc.get().uri("/index.html")).hasStatusOk().bodyText().contains("URL Shortener");
    }

    private void assertClicks(int expected) {
        assertThat(mvc.get().uri("/api/links/clicks")).bodyJson().extractingPath("$.clicks").isEqualTo(expected);
    }

    private void assertRedirects(String code, String longUrl) {
        assertThat(mvc.get().uri("/" + code)).hasStatus(302).hasHeader("Location", longUrl);
    }

    private MvcTestResult create(String json) {
        return mvc.post().uri("/api/links").contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }
}

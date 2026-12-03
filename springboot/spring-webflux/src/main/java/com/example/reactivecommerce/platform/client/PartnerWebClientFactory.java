package com.example.reactivecommerce.platform.client;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

import io.netty.channel.ChannelOption;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

/**
 * Builds one {@link WebClient} per partner. Each client is built on Spring Boot's
 * auto-configured {@code WebClient.Builder}, so it inherits the codecs and the Micrometer
 * observation: a span per call, and the W3C {@code traceparent} header is propagated.
 *
 * <p>Decisions:
 * <ul>
 *   <li><b>A dedicated connection pool per partner.</b> With one shared pool, a hanging carrier
 *       API would hold every connection and stall payments too.</li>
 *   <li><b>maxIdleTime below the partner's keep-alive.</b> This prevents "connection reset by
 *       peer" on a pooled connection that the server has already closed.</li>
 *   <li><b>pendingAcquireTimeout.</b> When the pool is exhausted, fail fast instead of queueing
 *       without bound.</li>
 *   <li><b>maxInMemorySize stays modest (1 MB).</b> Large payloads must be streamed
 *       ({@code bodyToFlux}), never aggregated.</li>
 * </ul>
 */
@Component
@EnableConfigurationProperties(PartnerProperties.class)
public class PartnerWebClientFactory implements DisposableBean {

    private static final int MAX_IN_MEMORY_BYTES = 1024 * 1024;

    private final WebClient.Builder builder;
    private final PartnerProperties properties;
    private final List<ConnectionProvider> pools = new CopyOnWriteArrayList<>();

    public PartnerWebClientFactory(WebClient.Builder builder, PartnerProperties properties) {
        this.builder = builder;
        this.properties = properties;
    }

    public WebClient create(String partner) {
        PartnerProperties.Endpoint endpoint = properties.endpoints() == null ? null : properties.endpoints().get(partner);
        if (endpoint == null || endpoint.baseUrl() == null) {
            throw new IllegalStateException("Missing configuration partners.endpoints." + partner + ".base-url");
        }
        ConnectionProvider pool = ConnectionProvider.builder("partner-" + partner)
                .maxConnections(endpoint.maxConnections())
                .pendingAcquireTimeout(endpoint.pendingAcquireTimeout())
                .maxIdleTime(Duration.ofSeconds(20))
                .maxLifeTime(Duration.ofMinutes(5))
                .evictInBackground(Duration.ofSeconds(30))
                .metrics(true) // reactor.netty.connection.provider.* gauges per pool
                .build();
        pools.add(pool);

        HttpClient http = HttpClient.create(pool)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) endpoint.connectTimeout().toMillis())
                .responseTimeout(endpoint.responseTimeout())
                .compress(true);

        return builder.clone()
                .baseUrl(endpoint.baseUrl().toString())
                .clientConnector(new ReactorClientHttpConnector(http))
                .exchangeStrategies(ExchangeStrategies.builder()
                        .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(MAX_IN_MEMORY_BYTES))
                        .build())
                .filter(PartnerFilters.correlationId())
                .filter(PartnerFilters.logging(partner))
                .build();
    }

    /** Pools hold sockets and event-loop resources: close them with the application context. */
    @Override
    public void destroy() {
        pools.forEach(ConnectionProvider::dispose);
    }
}

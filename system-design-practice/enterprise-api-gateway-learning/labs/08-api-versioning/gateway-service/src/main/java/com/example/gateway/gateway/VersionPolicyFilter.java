package com.example.gateway.gateway;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Applies the version lifecycle to every route that carries the metadata "api-version". */
@Component
public class VersionPolicyFilter implements GlobalFilter, Ordered {

    private final VersioningProperties properties;
    private final ProblemWriter problems;
    private final MeterRegistry meters;

    public VersionPolicyFilter(VersioningProperties properties, ProblemWriter problems, MeterRegistry meters) {
        this.properties = properties;
        this.problems = problems;
        this.meters = meters;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        Route route = exchange.getRequiredAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        Object version = route.getMetadata().get("api-version");
        if (version == null) {
            return chain.filter(exchange);
        }
        meters.counter("api.version.requests", "version", version.toString(), "consumer", consumer(exchange)).increment();

        HttpHeaders headers = exchange.getResponse().getHeaders();
        if (route.getMetadata().containsKey("selected-by-header")) {
            // Without Vary, a cache could serve v1 to a client that asked for v2.
            headers.add(HttpHeaders.VARY, "X-API-Version");
        }
        if (version.equals("unsupported")) {
            return problems.write(exchange, HttpStatus.BAD_REQUEST, "This API version is not supported.",
                    Map.of("supportedVersions", List.of("1", "2")));
        }
        if (version.equals("v1")) {
            headers.set(HttpHeaders.LINK, "<" + properties.migrationUrl() + ">; rel=\"deprecation\"");
            if (properties.isV1Gone(Instant.now())) {
                return problems.write(exchange, HttpStatus.GONE, "API version 1 is no longer available. Use version 2.",
                        Map.of("migrationUrl", properties.migrationUrl()));
            }
            headers.set("Deprecation", "@" + properties.deprecatedAt().getEpochSecond()); // RFC 9745
            headers.set("Sunset", DateTimeFormatter.RFC_1123_DATE_TIME.format(
                    properties.retiredAt().atOffset(ZoneOffset.UTC))); // RFC 8594
        }
        return chain.filter(exchange);
    }

    /** A fixed set of values: a client-controlled string as label could create unlimited time series. */
    private String consumer(ServerWebExchange exchange) {
        String client = exchange.getRequest().getHeaders().getFirst("X-Client-Id");
        return client != null && properties.consumers().contains(client) ? client : "unknown";
    }

    @Override
    public int getOrder() {
        return 0;
    }
}

package com.example.reactivecommerce.platform.client;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Outbound HTTP partners, keyed by name ({@code partners.endpoints.payment.base-url=...}).
 * Each value is set per partner, because a payment gateway and a bulk catalog feed need very
 * different timeouts and pool sizes.
 */
@ConfigurationProperties("partners")
public record PartnerProperties(Map<String, Endpoint> endpoints) {

    /**
     * @param connectTimeout        TCP connect budget. Keep it short: a partner that cannot accept a connection is down
     * @param responseTimeout       time between request sent and response headers (and between reads)
     * @param maxConnections        pool size for this partner alone (transport-level bulkhead)
     * @param pendingAcquireTimeout how long a request may wait for a pooled connection before failing fast
     */
    public record Endpoint(URI baseUrl,
                           @DefaultValue("1s") Duration connectTimeout,
                           @DefaultValue("5s") Duration responseTimeout,
                           @DefaultValue("50") int maxConnections,
                           @DefaultValue("2s") Duration pendingAcquireTimeout) {
    }
}

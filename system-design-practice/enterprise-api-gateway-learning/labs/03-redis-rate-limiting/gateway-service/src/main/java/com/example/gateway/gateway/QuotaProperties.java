package com.example.gateway.gateway;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("lab.quota")
public record QuotaProperties(
        Store store,
        int trustedProxyHops,
        Map<String, Policy> policies,
        Map<String, String> clients) {

    public enum Store { REDIS, MEMORY }

    /** Token bucket: refilled at replenishRate per second up to burstCapacity. */
    public record Policy(int replenishRate, int burstCapacity, @DefaultValue("1") int requestedTokens) {
    }
}

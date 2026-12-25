package com.example.gateway.gateway;

import java.time.Instant;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("lab.versioning")
public record VersioningProperties(
        Instant deprecatedAt,
        Instant retiredAt,
        Instant brownOutFrom,
        Instant brownOutUntil,
        String migrationUrl,
        Set<String> consumers) {

    boolean isV1Gone(Instant now) {
        boolean brownOut = brownOutFrom != null && brownOutUntil != null
                && !now.isBefore(brownOutFrom) && now.isBefore(brownOutUntil);
        return brownOut || !now.isBefore(retiredAt);
    }
}

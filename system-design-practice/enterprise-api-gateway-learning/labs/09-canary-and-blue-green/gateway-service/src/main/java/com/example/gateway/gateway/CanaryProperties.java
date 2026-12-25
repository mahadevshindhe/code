package com.example.gateway.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("lab.canary")
public record CanaryProperties(
        String stableUrl,
        String canaryUrl,
        int weight,
        Assignment assignment,
        boolean headerOverride) {

    public enum Assignment { RANDOM, STICKY }
}

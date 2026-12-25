package com.example.gateway.gateway;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("lab")
public record QuotaProperties(Map<String, Quota> quotas) {

    public record Quota(int rate, int burst) {
    }
}

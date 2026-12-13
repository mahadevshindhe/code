package com.sysdesign.discovery.client;

import com.sysdesign.discovery.registry.ServiceRegistry;
import com.sysdesign.discovery.registry.ServiceRegistry.Instance;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Predicate;

/**
 * Client-side discovery (Spring Cloud with Eureka or Consul): keep a local copy of the instance list,
 * refresh it on an interval, and balance calls across it. The copy keeps working if the registry is
 * down, but it can be stale: that window is where errors come from.
 */
public final class DiscoveryClient {

    public record CallResult(boolean succeeded, int attempts) {
    }

    private final ServiceRegistry registry;
    private final String service;
    private final Clock clock;
    private final Duration refreshInterval;
    private List<Instance> cached = List.of();
    private Instant lastRefresh = Instant.MIN;
    private int next;

    public DiscoveryClient(ServiceRegistry registry, String service, Clock clock, Duration refreshInterval) {
        this.registry = registry;
        this.service = service;
        this.clock = clock;
        this.refreshInterval = refreshInterval;
    }

    public List<Instance> cachedInstances() {
        refreshIfDue();
        return cached;
    }

    /**
     * Calls one instance (round robin); {@code reachable} stands in for the network. With
     * {@code retryOtherInstance}, a connection failure is retried once on the next instance, which is
     * safe because a refused connection never reached the server.
     */
    public CallResult call(Predicate<Instance> reachable, boolean retryOtherInstance) {
        refreshIfDue();
        if (cached.isEmpty()) {
            return new CallResult(false, 0);
        }
        int attempts = retryOtherInstance ? Math.min(2, cached.size()) : 1;
        for (int a = 1; a <= attempts; a++) {
            Instance target = cached.get(Math.floorMod(next++, cached.size()));
            if (reachable.test(target)) {
                return new CallResult(true, a);
            }
        }
        return new CallResult(false, attempts);
    }

    private void refreshIfDue() {
        Instant now = clock.instant();
        if (lastRefresh.equals(Instant.MIN) || !now.isBefore(lastRefresh.plus(refreshInterval))) {
            cached = registry.instances(service);
            lastRefresh = now;
        }
    }
}

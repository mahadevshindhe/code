package com.sysdesign.discovery;

import com.sysdesign.discovery.client.DiscoveryClient;
import com.sysdesign.discovery.registry.ServiceRegistry;
import com.sysdesign.discovery.registry.ServiceRegistry.Status;
import com.sysdesign.discovery.sim.DiscoverySimulation;
import com.sysdesign.discovery.sim.DiscoverySimulation.Report;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DiscoveryTest {

    private final ManualClock clock = new ManualClock();

    @Test
    void onlyUpInstancesAreReturned() {
        ServiceRegistry registry = new ServiceRegistry(clock, Duration.ofSeconds(90), true);
        List<String> events = new ArrayList<>();
        registry.watch(events::add);
        registry.register("orders", "a", "h", 1, Status.STARTING);
        registry.register("orders", "b", "h", 2, Status.UP);
        registry.register("users", "c", "h", 3, Status.UP);
        assertEquals(List.of("b"), registry.instances("orders").stream().map(ServiceRegistry.Instance::id).toList());
        registry.setStatus("a", Status.UP);
        registry.setStatus("b", Status.OUT_OF_SERVICE);
        assertEquals(List.of("a"), registry.instances("orders").stream().map(ServiceRegistry.Instance::id).toList());
        assertEquals(5, events.size());
        assertEquals(5, registry.version());
    }

    @Test
    void leasesExpireWithoutHeartbeats() {
        ServiceRegistry registry = new ServiceRegistry(clock, Duration.ofSeconds(90), false);
        registry.register("orders", "a", "h", 1, Status.UP);
        registry.register("orders", "b", "h", 2, Status.UP);
        clock.advance(Duration.ofSeconds(60));
        registry.heartbeat("a");
        clock.advance(Duration.ofSeconds(40));
        assertEquals(List.of("b"), registry.evictExpired());
        assertFalse(registry.heartbeat("b"), "evicted instances must re-register");
        assertTrue(registry.heartbeat("a"));
    }

    @Test
    void selfPreservationKeepsEntriesWhenManyExpireAtOnce() {
        ServiceRegistry registry = new ServiceRegistry(clock, Duration.ofSeconds(90), true);
        for (String id : List.of("a", "b", "c")) {
            registry.register("orders", id, "h", 1, Status.UP);
        }
        clock.advance(Duration.ofSeconds(120));
        registry.heartbeat("a");
        assertEquals(List.of(), registry.evictExpired());
        assertTrue(registry.inSelfPreservation());
        assertEquals(3, registry.instances("orders").size());
    }

    @Test
    void clientCachesUntilRefreshAndRetriesAnotherInstance() {
        ServiceRegistry registry = new ServiceRegistry(clock, Duration.ofSeconds(90), true);
        registry.register("orders", "a", "h", 1, Status.UP);
        registry.register("orders", "b", "h", 2, Status.UP);
        DiscoveryClient client = new DiscoveryClient(registry, "orders", clock, Duration.ofSeconds(30));
        assertEquals(2, client.cachedInstances().size());
        registry.deregister("b");
        assertEquals(2, client.cachedInstances().size(), "stale until the next refresh");
        clock.advance(Duration.ofSeconds(30));
        assertEquals(1, client.cachedInstances().size());

        registry.register("orders", "b", "h", 2, Status.UP);
        clock.advance(Duration.ofSeconds(30));
        assertTrue(client.call(i -> i.id().equals("a"), true).succeeded(), "b refuses, a answers");
        assertTrue(client.call(i -> i.id().equals("a"), true).succeeded());
    }

    @Test
    void crashCausesErrorsUntilEvictionAndRefresh() {
        Report defaults = DiscoverySimulation.crash(DiscoverySimulation.EUREKA_DEFAULTS, false);
        Report tuned = DiscoverySimulation.crash(DiscoverySimulation.TUNED, false);
        assertTrue(defaults.errorWindowSeconds() >= 90, "at least the lease: " + defaults);
        assertTrue(defaults.errorWindowSeconds() <= 90 + 60 + 30 + 30, "lease + eviction + refresh + heartbeat skew: " + defaults);
        assertTrue(tuned.errorWindowSeconds() < defaults.errorWindowSeconds() / 4, tuned + " vs " + defaults);
        Report retried = DiscoverySimulation.crash(DiscoverySimulation.EUREKA_DEFAULTS, true);
        assertEquals(0, retried.failedCalls());
        assertTrue(retried.failedAttempts() > 0, "the dead instance is still tried; callers just don't see it");
    }

    @Test
    void gracefulShutdownWithDrainHasNoErrors() {
        assertTrue(DiscoverySimulation.gracefulShutdown(DiscoverySimulation.EUREKA_DEFAULTS, Duration.ZERO).failedCalls() > 0);
        assertTrue(DiscoverySimulation.gracefulShutdown(DiscoverySimulation.EUREKA_DEFAULTS, Duration.ofSeconds(10)).failedCalls() > 0,
                "drain shorter than the client refresh interval is not enough");
        assertEquals(0, DiscoverySimulation.gracefulShutdown(DiscoverySimulation.EUREKA_DEFAULTS, Duration.ofSeconds(35)).failedCalls());
    }
}

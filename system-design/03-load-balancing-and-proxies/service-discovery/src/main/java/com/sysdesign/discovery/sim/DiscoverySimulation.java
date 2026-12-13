package com.sysdesign.discovery.sim;

import com.sysdesign.discovery.ManualClock;
import com.sysdesign.discovery.client.DiscoveryClient;
import com.sysdesign.discovery.registry.ServiceRegistry;
import com.sysdesign.discovery.registry.ServiceRegistry.Status;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

/**
 * Second-by-second simulation: three "orders" instances heartbeat to a registry, a client calls the
 * service 10 times a second, and at t=125 s one instance goes away, either by crashing or by a
 * graceful shutdown. Counts the calls that fail while the client's view is stale.
 */
public final class DiscoverySimulation {

    public record Settings(String name, Duration lease, Duration heartbeat, Duration eviction, Duration clientRefresh) {
    }

    /** Eureka's defaults: 90 s lease, 30 s heartbeats, eviction task every 60 s, client fetch every 30 s. */
    public static final Settings EUREKA_DEFAULTS = new Settings("Eureka defaults",
            Duration.ofSeconds(90), Duration.ofSeconds(30), Duration.ofSeconds(60), Duration.ofSeconds(30));
    public static final Settings TUNED = new Settings("tuned (15/5/5/5 s)",
            Duration.ofSeconds(15), Duration.ofSeconds(5), Duration.ofSeconds(5), Duration.ofSeconds(5));

    /** errorWindowSeconds: from the first to the last failed call. */
    public record Report(int calls, int failedCalls, int failedAttempts, long errorWindowSeconds) {
    }

    private static final int EVENT_AT = 125; // just after a client refresh (t=121), the unlucky case
    private static final int DURATION = 600;
    private static final int CALLS_PER_SECOND = 10;

    private DiscoverySimulation() {
    }

    /** orders-2 vanishes without a word (kill -9, lost host, OOM). */
    public static Report crash(Settings s, boolean retryOtherInstance) {
        return run(s, retryOtherInstance, Duration.ZERO, false);
    }

    /** orders-2 deregisters, keeps serving for {@code drain}, then exits (what a preStop hook or graceful shutdown does). */
    public static Report gracefulShutdown(Settings s, Duration drain) {
        return run(s, false, drain, true);
    }

    private static Report run(Settings s, boolean retry, Duration drain, boolean graceful) {
        ManualClock clock = new ManualClock();
        ServiceRegistry registry = new ServiceRegistry(clock, s.lease(), true);
        Set<String> serving = new HashSet<>(Set.of("orders-1", "orders-2", "orders-3"));
        Set<String> heartbeating = new HashSet<>(serving);
        serving.forEach(id -> registry.register("orders", id, "10.0.0." + id.charAt(7), 8080, Status.UP));
        DiscoveryClient client = new DiscoveryClient(registry, "orders", clock, s.clientRefresh());

        int calls = 0, failed = 0, failedAttempts = 0;
        long firstError = -1, lastError = -1;
        for (int t = 1; t <= DURATION; t++) {
            clock.advance(Duration.ofSeconds(1));
            if (t == EVENT_AT) {
                heartbeating.remove("orders-2");
                if (graceful) {
                    registry.deregister("orders-2");
                } else {
                    serving.remove("orders-2");
                }
            }
            if (graceful && t == EVENT_AT + drain.toSeconds()) {
                serving.remove("orders-2");
            }
            if (t % s.heartbeat().toSeconds() == 0) {
                heartbeating.forEach(registry::heartbeat);
            }
            if (t % s.eviction().toSeconds() == 0) {
                registry.evictExpired();
            }
            for (int c = 0; c < CALLS_PER_SECOND; c++) {
                DiscoveryClient.CallResult r = client.call(i -> serving.contains(i.id()), retry);
                calls++;
                failedAttempts += r.succeeded() ? r.attempts() - 1 : r.attempts();
                if (!r.succeeded()) {
                    failed++;
                    lastError = t;
                    if (firstError < 0) {
                        firstError = t;
                    }
                }
            }
        }
        return new Report(calls, failed, failedAttempts, firstError < 0 ? 0 : lastError - firstError + 1);
    }
}

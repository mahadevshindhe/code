package com.sysdesign.discovery;

import com.sysdesign.discovery.client.DiscoveryClient;
import com.sysdesign.discovery.registry.ServiceRegistry;
import com.sysdesign.discovery.registry.ServiceRegistry.Status;
import com.sysdesign.discovery.sim.DiscoverySimulation;
import com.sysdesign.discovery.sim.DiscoverySimulation.Report;
import com.sysdesign.discovery.sim.DiscoverySimulation.Settings;

import java.time.Duration;

/** Runs every service discovery scenario in order. */
public class DiscoveryDemo {

    public static void main(String[] args) {
        lifecycle();
        crash();
        graceful();
        selfPreservation();
    }

    static void lifecycle() {
        header("1. Registration, status and lease renewal");
        ManualClock clock = new ManualClock();
        ServiceRegistry registry = new ServiceRegistry(clock, Duration.ofSeconds(90), true);
        registry.watch(event -> System.out.println("  event: " + event));
        DiscoveryClient client = new DiscoveryClient(registry, "orders", clock, Duration.ZERO);
        registry.register("orders", "orders-1", "10.0.0.1", 8080, Status.UP);
        registry.register("orders", "orders-2", "10.0.0.2", 8080, Status.STARTING);
        System.out.println("client sees: " + ids(client) + "  (orders-2 is still warming up)");
        registry.setStatus("orders-2", Status.UP);
        System.out.println("client sees: " + ids(client));
        registry.setStatus("orders-1", Status.OUT_OF_SERVICE);
        System.out.println("client sees: " + ids(client) + "  (orders-1 taken out for maintenance, still registered)");
        clock.advance(Duration.ofSeconds(100));
        registry.heartbeat("orders-2");
        System.out.println("after 100 s, orders-2 renewed, orders-1 did not -> evicted: " + registry.evictExpired()
                + ", version " + registry.version());
        System.out.println("unknown instance heartbeats -> " + registry.heartbeat("orders-1") + " (it must re-register)");
    }

    static String ids(DiscoveryClient client) {
        return client.cachedInstances().stream().map(ServiceRegistry.Instance::id).toList().toString();
    }

    static void crash() {
        header("2. An instance crashes at t=125 s (3 instances, 10 calls/s for 10 min)");
        for (Settings s : new Settings[]{DiscoverySimulation.EUREKA_DEFAULTS, DiscoverySimulation.TUNED}) {
            print(s.name() + ", no retry", DiscoverySimulation.crash(s, false));
            print(s.name() + ", retry next", DiscoverySimulation.crash(s, true));
        }
    }

    static void graceful() {
        header("3. Graceful shutdown at t=125 s: deregister first, keep serving while clients refresh");
        Settings s = DiscoverySimulation.EUREKA_DEFAULTS;
        print("exit immediately", DiscoverySimulation.gracefulShutdown(s, Duration.ZERO));
        print("drain 10 s", DiscoverySimulation.gracefulShutdown(s, Duration.ofSeconds(10)));
        print("drain 35 s (> client refresh)", DiscoverySimulation.gracefulShutdown(s, Duration.ofSeconds(35)));
    }

    static void print(String label, Report r) {
        System.out.printf("%-34s failed calls %5d of %d, failed attempts %5d, errors for %3d s%n",
                label, r.failedCalls(), r.calls(), r.failedAttempts(), r.errorWindowSeconds());
    }

    static void selfPreservation() {
        header("4. Network partition: registry stops hearing 2 of 3 instances that are actually fine");
        for (boolean enabled : new boolean[]{false, true}) {
            ManualClock clock = new ManualClock();
            ServiceRegistry registry = new ServiceRegistry(clock, Duration.ofSeconds(90), enabled);
            for (int i = 1; i <= 3; i++) {
                registry.register("orders", "orders-" + i, "10.0.0." + i, 8080, Status.UP);
            }
            clock.advance(Duration.ofSeconds(120));
            registry.heartbeat("orders-1"); // only orders-1 is on the registry's side of the partition
            registry.evictExpired();
            System.out.printf("self-preservation %-3s -> registry lists %s%s%n", enabled ? "on" : "off",
                    registry.instances("orders").stream().map(ServiceRegistry.Instance::id).toList(),
                    registry.inSelfPreservation() ? "  (stale entries kept: better than sending all traffic to one node)" : "  (2 healthy instances lost)");
        }
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}

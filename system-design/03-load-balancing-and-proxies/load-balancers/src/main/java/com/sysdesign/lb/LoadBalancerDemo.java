package com.sysdesign.lb;

import com.sysdesign.lb.algorithms.Backend;
import com.sysdesign.lb.algorithms.Strategy;
import com.sysdesign.lb.health.HealthChecker;
import com.sysdesign.lb.l4.NamedBackend;
import com.sysdesign.lb.l4.TcpLoadBalancer;
import com.sysdesign.lb.sim.LoadSimulator;
import com.sysdesign.lb.sim.LoadSimulator.BackendSpec;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** Runs every load balancer scenario in order. */
public class LoadBalancerDemo {

    /** Four healthy backends and one degraded one (5x slower), 4 worker threads each. */
    static final List<BackendSpec> FLEET = List.of(
            new BackendSpec("b1", 20, 4), new BackendSpec("b2", 20, 4), new BackendSpec("b3", 20, 4),
            new BackendSpec("b4", 20, 4), new BackendSpec("slow", 100, 4));

    public static void main(String[] args) throws Exception {
        algorithms();
        weighted();
        ipHashSkew();
        healthChecks();
        l4Pinning();
    }

    static Map<String, Supplier<Strategy>> strategies() {
        Map<String, Supplier<Strategy>> s = new LinkedHashMap<>();
        s.put("round robin", Strategy::roundRobin);
        s.put("random", () -> Strategy.random(new Random(1)));
        s.put("least connections", Strategy::leastConnections);
        s.put("power of two choices", () -> Strategy.powerOfTwoChoices(new Random(1)));
        s.put("least response time", Strategy::leastResponseTime);
        return s;
    }

    static void algorithms() {
        header("1. Algorithms vs one degraded backend (600 req/s; healthy capacity 200 req/s each, slow one 40)");
        System.out.printf("%-22s %9s %9s %10s %16s%n", "strategy", "mean", "p50", "p99", "share to slow");
        strategies().forEach((name, s) -> {
            LoadSimulator.Result r = LoadSimulator.run(name, s.get(), FLEET, 600, 60_000, 1000, 42);
            System.out.printf("%-22s %7.0f ms %7.0f ms %8.0f ms %15.1f%%%n", name, r.meanMs(), r.p50Ms(), r.p99Ms(), 100 * r.share()[4]);
        });
    }

    static void weighted() {
        header("2. Smooth weighted round robin (weights a=5, b=1, c=1)");
        List<Backend> pool = List.of(new Backend("a", 5), new Backend("b", 1), new Backend("c", 1));
        Strategy wrr = Strategy.weightedRoundRobin();
        List<String> picks = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            picks.add(wrr.pick(pool, 0).name());
        }
        System.out.println(String.join(" ", picks) + "   (interleaved, not a burst of five a's)");
    }

    static void ipHashSkew() {
        header("3. IP hash with few clients (3 offices behind NAT, 5 backends)");
        List<Backend> pool = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            pool.add(new Backend("b" + i, 1));
        }
        Strategy hash = Strategy.ipHash();
        Map<String, Integer> counts = new LinkedHashMap<>();
        pool.forEach(b -> counts.put(b.name(), 0));
        long[] offices = {0x0A000001L, 0xC0A80001L, 0xAC100001L};
        Random random = new Random(3);
        for (int i = 0; i < 9000; i++) {
            counts.merge(hash.pick(pool, offices[random.nextInt(3)]).name(), 1, Integer::sum);
        }
        System.out.println("requests per backend: " + counts);
        List<Backend> scaled = new ArrayList<>(pool);
        scaled.add(new Backend("b6", 1));
        long moved = java.util.stream.LongStream.range(0, 10_000)
                .filter(ip -> !hash.pick(pool, ip).name().equals(hash.pick(scaled, ip).name())).count();
        System.out.printf("adding a 6th backend re-maps %.0f%% of 10,000 client IPs (sessions lost); see consistent-hashing%n", moved / 100.0);
    }

    static void healthChecks() {
        header("4. Active health checks (rise 2, fall 3)");
        HealthChecker checker = new HealthChecker(2, 3);
        boolean[] probes = {true, false, true, false, false, false, true, false, true, true};
        String trace = java.util.stream.IntStream.range(0, probes.length)
                .mapToObj(i -> (probes[i] ? "ok" : "FAIL") + "->" + (checker.record(probes[i]) == HealthChecker.State.HEALTHY ? "up" : "DOWN"))
                .collect(Collectors.joining("  "));
        System.out.println(trace);
        System.out.println("worst-case detection, 10 s interval, 2 s timeout, fall 3: "
                + HealthChecker.detectionTime(Duration.ofSeconds(10), Duration.ofSeconds(2), 3).toSeconds() + " s");
        System.out.print("slow start weight (100) over a 60 s window:");
        for (int s : new int[]{0, 15, 30, 45, 60}) {
            System.out.print("  t=" + s + "s:" + HealthChecker.slowStartWeight(100, Duration.ofSeconds(s), Duration.ofSeconds(60)));
        }
        System.out.println();
    }

    static void l4Pinning() throws Exception {
        header("5. L4 (TCP) balancing: connections are balanced, requests are not");
        try (NamedBackend a = new NamedBackend("backend-a"); NamedBackend b = new NamedBackend("backend-b");
             NamedBackend c = new NamedBackend("backend-c");
             TcpLoadBalancer lb = new TcpLoadBalancer(List.of(a.address(), b.address(), c.address()))) {
            URI uri = URI.create("http://127.0.0.1:" + lb.port() + "/");
            try (HttpClient keepAlive = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
                for (int i = 0; i < 30; i++) {
                    keepAlive.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
                }
            }
            System.out.printf("1 client, keep-alive, 30 requests  -> a=%d b=%d c=%d%n", a.requests(), b.requests(), c.requests());
            for (int i = 0; i < 30; i++) {
                try (HttpClient fresh = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
                    fresh.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
                }
            }
            System.out.printf("+30 clients, one request each      -> a=%d b=%d c=%d%n", a.requests(), b.requests(), c.requests());
            System.out.println("An L7 balancer parses HTTP and spreads requests even on one connection (see reverse-proxy).");
        }
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}

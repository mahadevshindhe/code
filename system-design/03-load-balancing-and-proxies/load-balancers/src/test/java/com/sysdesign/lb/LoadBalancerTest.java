package com.sysdesign.lb;

import com.sysdesign.lb.algorithms.Backend;
import com.sysdesign.lb.algorithms.Strategy;
import com.sysdesign.lb.health.HealthChecker;
import com.sysdesign.lb.health.HealthChecker.State;
import com.sysdesign.lb.l4.NamedBackend;
import com.sysdesign.lb.l4.TcpLoadBalancer;
import com.sysdesign.lb.sim.LoadSimulator;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class LoadBalancerTest {

    private static List<Backend> pool(int n) {
        List<Backend> backends = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            backends.add(new Backend("b" + i, 1));
        }
        return backends;
    }

    @Test
    void roundRobinCycles() {
        List<Backend> pool = pool(3);
        Strategy rr = Strategy.roundRobin();
        List<String> picks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            picks.add(rr.pick(pool, 0).name());
        }
        assertEquals(List.of("b0", "b1", "b2", "b0", "b1", "b2"), picks);
    }

    @Test
    void smoothWeightedRoundRobinInterleaves() {
        List<Backend> pool = List.of(new Backend("a", 5), new Backend("b", 1), new Backend("c", 1));
        Strategy wrr = Strategy.weightedRoundRobin();
        StringBuilder seq = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            seq.append(wrr.pick(pool, 0).name());
        }
        assertEquals("aabacaa", seq.toString(), "NGINX's documented sequence for weights 5,1,1");
    }

    @Test
    void leastConnectionsAndP2cAvoidBusyBackends() {
        List<Backend> pool = pool(2);
        for (int i = 0; i < 5; i++) {
            pool.get(0).requestStarted();
        }
        assertEquals("b1", Strategy.leastConnections().pick(pool, 0).name());
        Strategy p2c = Strategy.powerOfTwoChoices(new Random(1));
        int busyPicked = 0;
        for (int i = 0; i < 4000; i++) {
            if (p2c.pick(pool, 0).name().equals("b0")) {
                busyPicked++;
            }
        }
        assertEquals(0.25, busyPicked / 4000.0, 0.03, "busy backend only wins when both samples land on it");
    }

    @Test
    void ipHashIsStickyPerClient() {
        List<Backend> pool = pool(5);
        Strategy hash = Strategy.ipHash();
        assertSame(hash.pick(pool, 0xC0A80001L), hash.pick(pool, 0xC0A80001L));
    }

    @Test
    void loadAwareStrategiesBeatRoundRobinWithASlowBackend() {
        LoadSimulator.Result rr = LoadSimulator.run("rr", Strategy.roundRobin(), LoadBalancerDemo.FLEET, 600, 30_000, 1000, 7);
        LoadSimulator.Result lc = LoadSimulator.run("lc", Strategy.leastConnections(), LoadBalancerDemo.FLEET, 600, 30_000, 1000, 7);
        LoadSimulator.Result p2c = LoadSimulator.run("p2c", Strategy.powerOfTwoChoices(new Random(7)), LoadBalancerDemo.FLEET, 600, 30_000, 1000, 7);
        assertEquals(0.2, rr.share()[4], 0.001, "round robin gives the slow backend a fair 20%");
        assertTrue(lc.p99Ms() * 10 < rr.p99Ms(), "rr p99 " + rr.p99Ms() + " vs lc " + lc.p99Ms());
        assertTrue(p2c.p99Ms() * 10 < rr.p99Ms());
        assertTrue(lc.share()[4] < 0.1);
    }

    @Test
    void healthCheckNeedsConsecutiveResults() {
        HealthChecker checker = new HealthChecker(2, 3);
        checker.record(false);
        checker.record(false);
        assertEquals(State.HEALTHY, checker.record(true), "a success resets the failure streak");
        checker.record(false);
        checker.record(false);
        assertEquals(State.UNHEALTHY, checker.record(false));
        assertEquals(State.UNHEALTHY, checker.record(true));
        assertEquals(State.HEALTHY, checker.record(true));
        assertEquals(Duration.ofSeconds(32), HealthChecker.detectionTime(Duration.ofSeconds(10), Duration.ofSeconds(2), 3));
        assertEquals(50, HealthChecker.slowStartWeight(100, Duration.ofSeconds(30), Duration.ofSeconds(60)));
        assertEquals(1, HealthChecker.slowStartWeight(100, Duration.ZERO, Duration.ofSeconds(60)));
    }

    @Test
    void l4BalancerPinsKeptAliveConnections() throws Exception {
        try (NamedBackend a = new NamedBackend("a"); NamedBackend b = new NamedBackend("b");
             TcpLoadBalancer lb = new TcpLoadBalancer(List.of(a.address(), b.address()))) {
            URI uri = URI.create("http://127.0.0.1:" + lb.port() + "/");
            try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
                for (int i = 0; i < 10; i++) {
                    assertEquals(200, client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString()).statusCode());
                }
            }
            assertEquals(10, Math.max(a.requests(), b.requests()), "all 10 requests on one backend");
            assertEquals(1, lb.connectionsTo(a.address()) + lb.connectionsTo(b.address()));
        }
    }
}

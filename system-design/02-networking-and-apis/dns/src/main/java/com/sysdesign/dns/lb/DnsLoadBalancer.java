package com.sysdesign.dns.lb;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Routing policies of an authoritative DNS service such as Route 53, Cloud DNS or NS1.
 * DNS only chooses which address the client gets; it never sees the traffic itself.
 */
public final class DnsLoadBalancer {

    public enum Policy { ROUND_ROBIN, WEIGHTED, GEO, FAILOVER }

    public record Endpoint(String ip, String region, int weight, boolean primary) {
    }

    private final List<Endpoint> endpoints;
    private final Set<String> unhealthy = ConcurrentHashMap.newKeySet();
    private final AtomicInteger rotation = new AtomicInteger();
    private final Random random;

    public DnsLoadBalancer(List<Endpoint> endpoints, Random random) {
        this.endpoints = List.copyOf(endpoints);
        this.random = random;
    }

    /** What a health checker does when an endpoint stops answering. */
    public void markDown(String ip) {
        unhealthy.add(ip);
    }

    public void markUp(String ip) {
        unhealthy.remove(ip);
    }

    /** The addresses returned for one query; clients normally use the first. */
    public List<String> answer(Policy policy, String clientRegion) {
        List<Endpoint> healthy = endpoints.stream().filter(e -> !unhealthy.contains(e.ip())).toList();
        if (healthy.isEmpty()) {
            healthy = endpoints; // fail open, as Route 53 does: a possibly-down answer beats no answer
        }
        return switch (policy) {
            case ROUND_ROBIN -> {
                List<String> ips = new ArrayList<>(healthy.stream().map(Endpoint::ip).toList());
                Collections.rotate(ips, -Math.floorMod(rotation.getAndIncrement(), ips.size()));
                yield ips;
            }
            case WEIGHTED -> List.of(weightedPick(healthy).ip());
            case GEO -> List.of(healthy.stream()
                    .filter(e -> e.region().equals(clientRegion))
                    .findFirst().orElse(healthy.getFirst()).ip());
            case FAILOVER -> List.of(healthy.stream()
                    .filter(Endpoint::primary)
                    .findFirst().orElse(healthy.getFirst()).ip());
        };
    }

    private Endpoint weightedPick(List<Endpoint> candidates) {
        int total = candidates.stream().mapToInt(Endpoint::weight).sum();
        int ticket = random.nextInt(total);
        for (Endpoint e : candidates) {
            ticket -= e.weight();
            if (ticket < 0) {
                return e;
            }
        }
        throw new IllegalStateException("weights must be positive");
    }
}

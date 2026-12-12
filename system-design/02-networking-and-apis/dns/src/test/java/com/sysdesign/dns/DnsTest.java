package com.sysdesign.dns;

import com.sysdesign.dns.hierarchy.DnsNetwork;
import com.sysdesign.dns.jvm.JvmDnsCache;
import com.sysdesign.dns.lb.DnsLoadBalancer;
import com.sysdesign.dns.lb.DnsLoadBalancer.Endpoint;
import com.sysdesign.dns.lb.DnsLoadBalancer.Policy;
import com.sysdesign.dns.resolver.RecursiveResolver;
import com.sysdesign.dns.ttl.TtlTradeoff;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class DnsTest {

    private final ManualClock clock = new ManualClock();
    private final DnsNetwork network = DnsNetwork.sample();
    private final RecursiveResolver resolver = new RecursiveResolver(network, clock);

    @Test
    void coldLookupWalksTheHierarchyAndFollowsCname() {
        assertEquals(List.of("203.0.113.10", "203.0.113.11"), resolver.resolve("www.shop.com"));
        assertEquals(6, resolver.upstreamQueries(), "root, TLD, shop.com for the CNAME; root, TLD, cdn.net for the A");
        assertEquals(2, network.server(DnsNetwork.ROOT).queries());
    }

    @Test
    void cacheServesUntilEachRecordsTtlExpires() {
        resolver.resolve("www.shop.com");
        resolver.resolve("www.shop.com");
        assertEquals(6, resolver.upstreamQueries(), "warm cache sends nothing");

        clock.advance(Duration.ofSeconds(21));
        resolver.resolve("www.shop.com");
        assertEquals(7, resolver.upstreamQueries(), "only the 20 s CDN record is refetched, straight from ns1.cdn.net");

        resolver.resolve("api.shop.com");
        assertEquals(8, resolver.upstreamQueries(), "shop.com delegation is cached, so root and TLD are skipped");
    }

    @Test
    void nxdomainIsCachedForTheNegativeTtl() {
        assertThrows(RecursiveResolver.NxDomainException.class, () -> resolver.resolve("payments.shop.com"));
        int afterFirst = resolver.upstreamQueries();
        clock.advance(Duration.ofSeconds(299));
        assertThrows(RecursiveResolver.NxDomainException.class, () -> resolver.resolve("payments.shop.com"));
        assertEquals(afterFirst, resolver.upstreamQueries());
        clock.advance(Duration.ofSeconds(2));
        assertThrows(RecursiveResolver.NxDomainException.class, () -> resolver.resolve("payments.shop.com"));
        assertEquals(afterFirst + 1, resolver.upstreamQueries());
    }

    @Test
    void routingPolicies() {
        DnsLoadBalancer lb = new DnsLoadBalancer(List.of(
                new Endpoint("a", "us-east", 90, true),
                new Endpoint("b", "eu-west", 10, false)), new Random(1));

        assertNotEquals(lb.answer(Policy.ROUND_ROBIN, "x").getFirst(), lb.answer(Policy.ROUND_ROBIN, "x").getFirst());

        Map<String, Integer> counts = new HashMap<>();
        for (int i = 0; i < 10_000; i++) {
            counts.merge(lb.answer(Policy.WEIGHTED, "x").getFirst(), 1, Integer::sum);
        }
        assertEquals(0.9, counts.get("a") / 10_000.0, 0.02);

        assertEquals(List.of("b"), lb.answer(Policy.GEO, "eu-west"));
        assertEquals(List.of("a"), lb.answer(Policy.GEO, "sa-east"), "no local endpoint: first healthy");
        assertEquals(List.of("a"), lb.answer(Policy.FAILOVER, "eu-west"));

        lb.markDown("a");
        assertEquals(List.of("b"), lb.answer(Policy.FAILOVER, "us-east"));
        lb.markDown("b");
        assertEquals(2, lb.answer(Policy.ROUND_ROBIN, "x").size(), "all unhealthy: fail open");
    }

    @Test
    void ttlTradeoffs() {
        assertEquals(3333.3, TtlTradeoff.authoritativeQps(200_000, Duration.ofMinutes(1)), 0.1);
        assertEquals(Duration.ofSeconds(330), TtlTradeoff.worstCaseFailover(Duration.ofSeconds(30), Duration.ofMinutes(5)));
        assertEquals(0.8, TtlTradeoff.fractionOnOldAddress(Duration.ofSeconds(60), Duration.ofSeconds(300), 0), 1e-9);
        assertEquals(0.02, TtlTradeoff.fractionOnOldAddress(Duration.ofSeconds(60), Duration.ofSeconds(30), 0.02), 1e-9);
    }

    @Test
    void jvmResolvesLocalhost() throws Exception {
        assertFalse(JvmDnsCache.resolve("localhost").isEmpty());
        assertNotNull(JvmDnsCache.negativeTtl());
    }
}

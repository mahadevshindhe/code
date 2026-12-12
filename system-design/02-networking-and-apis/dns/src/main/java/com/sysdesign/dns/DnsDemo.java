package com.sysdesign.dns;

import com.sysdesign.dns.hierarchy.DnsNetwork;
import com.sysdesign.dns.jvm.JvmDnsCache;
import com.sysdesign.dns.lb.DnsLoadBalancer;
import com.sysdesign.dns.lb.DnsLoadBalancer.Endpoint;
import com.sysdesign.dns.lb.DnsLoadBalancer.Policy;
import com.sysdesign.dns.resolver.RecursiveResolver;
import com.sysdesign.dns.ttl.TtlTradeoff;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/** Runs every DNS scenario in order. */
public class DnsDemo {

    public static void main(String[] args) throws Exception {
        resolution();
        negativeCaching();
        loadBalancing();
        ttl();
        jvmCache();
    }

    static void resolution() {
        header("1. Recursive resolution and caching (www.shop.com -> CNAME -> CDN)");
        DnsNetwork network = DnsNetwork.sample();
        ManualClock clock = new ManualClock();
        RecursiveResolver resolver = new RecursiveResolver(network, clock);
        lookup(resolver, "www.shop.com", "cold cache");
        lookup(resolver, "www.shop.com", "warm cache");
        clock.advance(Duration.ofSeconds(30));
        lookup(resolver, "www.shop.com", "+30 s (CDN A record, TTL 20 s, expired)");
        clock.advance(Duration.ofHours(2));
        lookup(resolver, "www.shop.com", "+2 h (CNAME, TTL 1 h, expired too)");
        lookup(resolver, "api.shop.com", "api.shop.com (shop.com delegation cached)");
        for (String server : List.of(DnsNetwork.ROOT, "a.gtld-servers.net", "ns1.shop-dns.com", "ns1.cdn.net")) {
            System.out.printf("  queries received by %-20s %d%n", server, network.server(server).queries());
        }
    }

    static void negativeCaching() {
        header("2. NXDOMAIN is cached too (negative TTL 300 s from the zone)");
        ManualClock clock = new ManualClock();
        RecursiveResolver resolver = new RecursiveResolver(DnsNetwork.sample(), clock);
        for (String when : List.of("first lookup", "again, 1 min later")) {
            int before = resolver.upstreamQueries();
            try {
                resolver.resolve("payments.shop.com");
            } catch (RecursiveResolver.NxDomainException e) {
                System.out.printf("%-22s -> %s, %d upstream queries%n", when, e.getMessage(), resolver.upstreamQueries() - before);
            }
            clock.advance(Duration.ofMinutes(1));
        }
        System.out.println("Create the record now and clients still get NXDOMAIN for up to 4 more minutes.");
    }

    static void loadBalancing() {
        header("3. DNS-based load balancing policies");
        DnsLoadBalancer lb = new DnsLoadBalancer(List.of(
                new Endpoint("198.51.100.1", "us-east", 80, true),
                new Endpoint("198.51.100.2", "eu-west", 10, false),
                new Endpoint("198.51.100.3", "ap-south", 10, false)), new Random(42));
        System.out.println("ROUND_ROBIN first address over 9000 queries: " + firstAddressCounts(lb, Policy.ROUND_ROBIN, 9000));
        System.out.println("WEIGHTED 80/10/10 over 10000 queries:       " + firstAddressCounts(lb, Policy.WEIGHTED, 10000));
        for (String region : List.of("us-east", "eu-west", "ap-south", "sa-east")) {
            System.out.printf("GEO client in %-8s -> %s%n", region, lb.answer(Policy.GEO, region));
        }
        System.out.println("FAILOVER, primary healthy  -> " + lb.answer(Policy.FAILOVER, "eu-west"));
        lb.markDown("198.51.100.1");
        System.out.println("FAILOVER, primary down     -> " + lb.answer(Policy.FAILOVER, "eu-west"));
        System.out.println("GEO us-east, primary down  -> " + lb.answer(Policy.GEO, "us-east"));
        lb.markDown("198.51.100.2");
        lb.markDown("198.51.100.3");
        System.out.println("all down (fails open)      -> " + lb.answer(Policy.ROUND_ROBIN, "us-east"));
    }

    static Map<String, Integer> firstAddressCounts(DnsLoadBalancer lb, Policy policy, int queries) {
        Map<String, Integer> counts = new TreeMap<>();
        for (int i = 0; i < queries; i++) {
            counts.merge(lb.answer(policy, "us-east").getFirst(), 1, Integer::sum);
        }
        return counts;
    }

    static void ttl() {
        header("4. Choosing a TTL (200,000 resolvers, health check detects failure in 30 s)");
        System.out.printf("%-8s %16s %20s %28s%n", "TTL", "auth. QPS", "worst-case failover", "on old IP 60 s after change");
        for (int seconds : new int[]{30, 60, 300, 3600, 86400}) {
            Duration ttl = Duration.ofSeconds(seconds);
            System.out.printf("%-8s %16.0f %20s %27.0f%%%n", seconds + " s",
                    TtlTradeoff.authoritativeQps(200_000, ttl),
                    TtlTradeoff.worstCaseFailover(Duration.ofSeconds(30), ttl).toSeconds() + " s",
                    100 * TtlTradeoff.fractionOnOldAddress(Duration.ofSeconds(60), ttl, 0.02));
        }
        System.out.println("(assumes 2% of clients ignore TTLs: old JVMs, embedded devices, some ISPs)");
    }

    static void jvmCache() throws Exception {
        header("5. The JVM's own DNS cache");
        System.out.println("networkaddress.cache.ttl          = " + JvmDnsCache.positiveTtl());
        System.out.println("networkaddress.cache.negative.ttl = " + JvmDnsCache.negativeTtl());
        System.out.println("localhost resolves to " + JvmDnsCache.resolve("localhost"));
    }

    private static void lookup(RecursiveResolver resolver, String name, String label) {
        int before = resolver.upstreamQueries();
        List<String> ips = resolver.resolve(name);
        System.out.printf("%-44s -> %s, %d upstream queries%n", label, ips, resolver.upstreamQueries() - before);
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}

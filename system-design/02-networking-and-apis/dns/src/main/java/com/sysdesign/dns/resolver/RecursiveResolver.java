package com.sysdesign.dns.resolver;

import com.sysdesign.dns.hierarchy.DnsNetwork;
import com.sysdesign.dns.hierarchy.DnsRecord;
import com.sysdesign.dns.hierarchy.DnsRecord.Type;
import com.sysdesign.dns.hierarchy.NameServer;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A caching recursive resolver, like your ISP's, 8.8.8.8 or the VPC resolver. It walks
 * root -> TLD -> authoritative, follows CNAMEs, and caches answers, delegations and
 * NXDOMAIN for their TTLs.
 */
public final class RecursiveResolver {

    public static final class NxDomainException extends RuntimeException {
        public NxDomainException(String name) {
            super("NXDOMAIN " + name);
        }
    }

    private record Entry(List<DnsRecord> records, Instant expires) {
    }

    private static final int MAX_CNAME_CHAIN = 8;

    private final DnsNetwork network;
    private final Clock clock;
    private final Map<String, Entry> cache = new HashMap<>();
    private int upstreamQueries;

    public RecursiveResolver(DnsNetwork network, Clock clock) {
        this.network = network;
        this.clock = clock;
    }

    /** Returns the IP addresses for a name, following CNAMEs. */
    public List<String> resolve(String name) {
        String current = name;
        for (int i = 0; i < MAX_CNAME_CHAIN; i++) {
            List<DnsRecord> answer = lookup(current);
            if (answer.isEmpty()) {
                throw new NxDomainException(current);
            }
            if (answer.getFirst().type() == Type.CNAME) {
                current = answer.getFirst().value();
                continue;
            }
            return answer.stream().map(DnsRecord::value).toList();
        }
        throw new IllegalStateException("CNAME chain longer than " + MAX_CNAME_CHAIN + " for " + name);
    }

    /** Queries sent to name servers so far; cache hits send none. */
    public int upstreamQueries() {
        return upstreamQueries;
    }

    private List<DnsRecord> lookup(String name) {
        Entry cached = fresh(name);
        if (cached != null) {
            return cached.records();
        }
        String server = closestKnownServer(name);
        while (true) {
            upstreamQueries++;
            NameServer.Response response = network.server(server).query(name);
            switch (response.kind()) {
                case ANSWER -> {
                    put(name, response.records(), minTtl(response.records()));
                    return response.records();
                }
                case NXDOMAIN -> {
                    put(name, List.of(), response.negativeTtlSeconds());
                    return List.of();
                }
                case REFERRAL -> {
                    DnsRecord ns = response.records().getFirst();
                    put("NS:" + ns.name(), response.records(), ns.ttlSeconds());
                    server = ns.value();
                }
            }
        }
    }

    /** Starts at the deepest delegation still cached, so a warm resolver skips root and TLD. */
    private String closestKnownServer(String name) {
        for (String zone = name; zone != null; zone = parent(zone)) {
            Entry ns = fresh("NS:" + zone);
            if (ns != null) {
                return ns.records().getFirst().value();
            }
        }
        return DnsNetwork.ROOT;
    }

    private static String parent(String name) {
        int dot = name.indexOf('.');
        return dot < 0 ? null : name.substring(dot + 1);
    }

    private Entry fresh(String key) {
        Entry entry = cache.get(key);
        return entry != null && clock.instant().isBefore(entry.expires()) ? entry : null;
    }

    private void put(String key, List<DnsRecord> records, long ttlSeconds) {
        cache.put(key, new Entry(records, clock.instant().plusSeconds(ttlSeconds)));
    }

    private static long minTtl(List<DnsRecord> records) {
        return records.stream().mapToLong(DnsRecord::ttlSeconds).min().orElse(0);
    }
}

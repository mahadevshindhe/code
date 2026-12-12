package com.sysdesign.dns.hierarchy;

import com.sysdesign.dns.hierarchy.DnsRecord.Type;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * An authoritative server for one zone. It answers what it owns, refers the caller to the
 * server of a delegated child zone, or says the name does not exist (NXDOMAIN).
 */
public final class NameServer {

    public enum Kind { ANSWER, REFERRAL, NXDOMAIN }

    /** For REFERRAL the records are the child zone's NS records; for NXDOMAIN, ttl says how long to cache the "no". */
    public record Response(Kind kind, List<DnsRecord> records, long negativeTtlSeconds) {
    }

    private final String name;
    private final String zone;
    private final List<DnsRecord> records;
    private final long negativeTtlSeconds;
    private final AtomicInteger queries = new AtomicInteger();

    public NameServer(String name, String zone, long negativeTtlSeconds, List<DnsRecord> records) {
        this.name = name;
        this.zone = zone;
        this.negativeTtlSeconds = negativeTtlSeconds;
        this.records = List.copyOf(records);
    }

    public Response query(String qname) {
        queries.incrementAndGet();
        List<DnsRecord> answer = records.stream()
                .filter(r -> r.name().equals(qname) && r.type() != Type.NS)
                .toList();
        if (!answer.isEmpty()) {
            return new Response(Kind.ANSWER, answer, 0);
        }
        // Delegation: the deepest child zone that contains the name.
        return records.stream()
                .filter(r -> r.type() == Type.NS && !r.name().equals(zone) && isWithin(qname, r.name()))
                .map(DnsRecord::name)
                .max(Comparator.comparingInt(String::length))
                .map(child -> new Response(Kind.REFERRAL,
                        records.stream().filter(r -> r.type() == Type.NS && r.name().equals(child)).toList(), 0))
                .orElseGet(() -> new Response(Kind.NXDOMAIN, List.of(), negativeTtlSeconds));
    }

    public static boolean isWithin(String name, String zone) {
        return zone.equals(".") || name.equals(zone) || name.endsWith("." + zone);
    }

    public String name() {
        return name;
    }

    public int queries() {
        return queries.get();
    }
}

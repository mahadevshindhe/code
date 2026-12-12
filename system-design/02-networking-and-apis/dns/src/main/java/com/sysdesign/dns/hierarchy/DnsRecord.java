package com.sysdesign.dns.hierarchy;

/** One resource record. Names are written without the trailing dot for readability. */
public record DnsRecord(String name, Type type, String value, long ttlSeconds) {

    public enum Type { A, CNAME, NS }

    public static DnsRecord a(String name, String ip, long ttl) {
        return new DnsRecord(name, Type.A, ip, ttl);
    }

    public static DnsRecord cname(String name, String target, long ttl) {
        return new DnsRecord(name, Type.CNAME, target, ttl);
    }

    public static DnsRecord ns(String zone, String server, long ttl) {
        return new DnsRecord(zone, Type.NS, server, ttl);
    }
}

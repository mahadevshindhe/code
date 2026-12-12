package com.sysdesign.dns.hierarchy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The servers a resolver can reach, keyed by host name.
 * shortcut: servers are looked up by name directly instead of through glue A records; fine for a model.
 */
public final class DnsNetwork {

    public static final String ROOT = "a.root-servers.net";

    private final Map<String, NameServer> servers = new HashMap<>();

    public DnsNetwork add(NameServer server) {
        servers.put(server.name(), server);
        return this;
    }

    public NameServer server(String name) {
        NameServer server = servers.get(name);
        if (server == null) {
            throw new IllegalArgumentException("unknown name server " + name);
        }
        return server;
    }

    /**
     * www.shop.com is a CNAME to the CDN (shop.cdn.net), the common setup for a website behind a CDN.
     * api.shop.com is an A record with a short TTL so it can fail over quickly.
     */
    public static DnsNetwork sample() {
        return new DnsNetwork()
                .add(new NameServer(ROOT, ".", 3600, List.of(
                        DnsRecord.ns("com", "a.gtld-servers.net", 172800),
                        DnsRecord.ns("net", "a.gtld-servers.net", 172800))))
                .add(new NameServer("a.gtld-servers.net", "com", 900, List.of(
                        DnsRecord.ns("shop.com", "ns1.shop-dns.com", 172800),
                        DnsRecord.ns("cdn.net", "ns1.cdn.net", 172800))))
                .add(new NameServer("ns1.shop-dns.com", "shop.com", 300, List.of(
                        DnsRecord.cname("www.shop.com", "shop.cdn.net", 3600),
                        DnsRecord.a("api.shop.com", "10.0.1.10", 60))))
                .add(new NameServer("ns1.cdn.net", "cdn.net", 60, List.of(
                        DnsRecord.a("shop.cdn.net", "203.0.113.10", 20),
                        DnsRecord.a("shop.cdn.net", "203.0.113.11", 20))));
    }
}

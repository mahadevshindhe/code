# DNS

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

The **Domain Name System** maps names (`api.shop.com`) to records: addresses, aliases, mail servers and more. It is a globally distributed, hierarchical, heavily cached, eventually consistent database. Every request your system serves starts with a DNS lookup somewhere.

### The hierarchy

```
                     . (root, 13 named server sets, anycast)
          ┌──────────┴──────────┐
         com                   net            <- TLD servers (Verisign, ...)
          │                     │
       shop.com              cdn.net          <- authoritative servers (Route 53, Cloudflare, your own)
     ┌────┴─────┐               │
 www.shop.com  api.shop.com   shop.cdn.net
```

Each level only knows who is responsible for the level below (**delegation** via NS records).

### Who does what

| Component | Role | Examples |
|---|---|---|
| **Stub resolver** | Library in the OS or JVM; asks one recursive resolver | `getaddrinfo`, `InetAddress` |
| **Recursive resolver** | Walks the hierarchy for you and **caches** | ISP resolver, 8.8.8.8, 1.1.1.1, AWS VPC resolver, CoreDNS in Kubernetes |
| **Authoritative server** | Owns a zone; gives the final answer | Route 53, Cloud DNS, Azure DNS, Cloudflare, NS1 |

### Resolving `www.shop.com` with a cold cache

```
resolver -> root:            "www.shop.com?"  -> "ask a.gtld-servers.net (com)"
resolver -> gtld:            "www.shop.com?"  -> "ask ns1.shop-dns.com (shop.com)"
resolver -> ns1.shop-dns:    "www.shop.com?"  -> "CNAME shop.cdn.net"
resolver -> root:            "shop.cdn.net?"  -> "ask a.gtld-servers.net (net)"
resolver -> gtld:            "shop.cdn.net?"  -> "ask ns1.cdn.net (cdn.net)"
resolver -> ns1.cdn.net:     "shop.cdn.net?"  -> "A 203.0.113.10, 203.0.113.11"
```

Six queries cold. A warm resolver answers from cache with zero.

### Record types you will design with

| Type | Purpose | Example |
|---|---|---|
| A / AAAA | Name → IPv4 / IPv6 | `api.shop.com A 10.0.1.10` |
| CNAME | Alias to another name (not allowed at the zone apex) | `www.shop.com CNAME shop.cdn.net` |
| ALIAS / ANAME | Provider-specific apex alias (Route 53 Alias) | `shop.com ALIAS my-alb-123.elb.amazonaws.com` |
| NS | Delegates a zone | `shop.com NS ns1.shop-dns.com` |
| MX | Mail servers | `shop.com MX 10 mail.shop.com` |
| TXT | Verification, SPF, DKIM, DMARC | `"v=spf1 include:_spf.google.com ~all"` |
| SRV | Service host and port | `_grpc._tcp.orders SRV 10 5 9090 orders-1` (used by service discovery) |
| CAA | Which CAs may issue certificates for the domain | `shop.com CAA 0 issue "letsencrypt.org"` |
| SOA | Zone metadata, including the **negative-cache TTL** | |

### TTL: the most important number in DNS

Every record has a **TTL** (time to live). Resolvers, operating systems, the JVM and browsers may cache the answer that long. A TTL is a promise you cannot take back: once an answer is cached, you cannot recall it. You can only wait.

## 2. Why It Matters for an Architect

- **Failover speed is bounded by TTL.** A region failover via DNS takes at least health-check detection + TTL. A 1-hour TTL means up to an hour of traffic going to a dead region.
- **DNS is a load balancer**, a coarse one: GeoDNS, latency-based, weighted (canary, blue-green) and failover routing all happen in DNS before traffic reaches any LB.
- **DNS is a dependency** with its own outages (the Dyn DDoS in 2016 and others). Clients that cannot resolve are just as down as clients that cannot connect.
- **Service discovery** in Kubernetes is DNS (`orders.default.svc.cluster.local`), and so is AWS Cloud Map. Caching behavior there decides how fast clients notice new pods.
- **Migrations** (new load balancer, new CDN, new cloud) are DNS cutovers, and they need TTLs lowered days in advance.
- **The JVM caches DNS itself**, separately from the OS. Misconfigured, it keeps calling an old database IP after a failover.

## 3. Scenario: Resolution and Caching

[`RecursiveResolver`](src/main/java/com/sysdesign/dns/resolver/RecursiveResolver.java) walks the [`sample`](src/main/java/com/sysdesign/dns/hierarchy/DnsNetwork.java) hierarchy, follows CNAMEs, and caches answers and delegations per TTL:

```
cold cache                                   -> [203.0.113.10, 203.0.113.11], 6 upstream queries
warm cache                                   -> [203.0.113.10, 203.0.113.11], 0 upstream queries
+30 s (CDN A record, TTL 20 s, expired)      -> [203.0.113.10, 203.0.113.11], 1 upstream queries
+2 h (CNAME, TTL 1 h, expired too)           -> [203.0.113.10, 203.0.113.11], 2 upstream queries
api.shop.com (shop.com delegation cached)    -> [10.0.1.10], 1 upstream queries
  queries received by a.root-servers.net   2
  queries received by a.gtld-servers.net   2
  queries received by ns1.shop-dns.com     3
  queries received by ns1.cdn.net          3
```

- Each record expires on its own TTL. The CDN's 20 s A record is refreshed often; the CNAME and delegations (2 days) almost never.
- Cached **delegations** mean a warm resolver goes straight to the authoritative server. Root and TLD servers see a tiny fraction of traffic.
- Why the CDN uses a short TTL: it changes which edge IPs you get based on load and health.

## 4. Scenario: Negative Caching

```
first lookup           -> NXDOMAIN payments.shop.com, 3 upstream queries
again, 1 min later     -> NXDOMAIN payments.shop.com, 0 upstream queries
Create the record now and clients still get NXDOMAIN for up to 4 more minutes.
```

"Does not exist" is cached too, for the SOA's negative TTL. Classic incident: a deploy script calls the service before its DNS record is created, the NXDOMAIN gets cached, and the service is unreachable for minutes after the record appears. **Create DNS records before anything queries them.**

## 5. Scenario: DNS-based Load Balancing

[`DnsLoadBalancer`](src/main/java/com/sysdesign/dns/lb/DnsLoadBalancer.java) implements the common routing policies:

```
ROUND_ROBIN first address over 9000 queries: {198.51.100.1=3000, 198.51.100.2=3000, 198.51.100.3=3000}
WEIGHTED 80/10/10 over 10000 queries:       {198.51.100.1=7931, 198.51.100.2=1058, 198.51.100.3=1011}
GEO client in us-east  -> [198.51.100.1]
GEO client in eu-west  -> [198.51.100.2]
GEO client in ap-south -> [198.51.100.3]
GEO client in sa-east  -> [198.51.100.1]
FAILOVER, primary healthy  -> [198.51.100.1]
FAILOVER, primary down     -> [198.51.100.2]
GEO us-east, primary down  -> [198.51.100.2]
all down (fails open)      -> [198.51.100.1, 198.51.100.2, 198.51.100.3]
```

| Policy | Use it for | Caveat |
|---|---|---|
| Round robin (multi-value) | Spreading clients across a few IPs | Even per query, not per request: a big resolver (a whole ISP) sends all its users to one IP for a TTL |
| Weighted | Canary (95/5), blue-green cutover, gradual migration | Granularity is per resolver, not per user |
| Geo / latency-based | Send users to the nearest region | The resolver's location may not be the user's (EDNS Client Subnet helps) |
| Failover | Active-passive regions | Only as fast as health check + TTL |

**Fail open** when every endpoint looks unhealthy: health checks can be wrong (a broken checker), and returning nothing guarantees an outage.

**DNS LB vs a real load balancer:** DNS picks an address once per TTL per resolver. It cannot see connections, does not retry, and cannot drain a server. Use DNS for **global** traffic steering between regions or LBs, and L4/L7 load balancers within a region.

## 6. Scenario: Choosing a TTL

[`TtlTradeoff`](src/main/java/com/sysdesign/dns/ttl/TtlTradeoff.java):

```
TTL             auth. QPS  worst-case failover  on old IP 60 s after change
30 s                 6667                 60 s                           2%
60 s                 3333                 90 s                           2%
300 s                 667                330 s                          80%
3600 s                 56               3630 s                          98%
86400 s                 2              86430 s                         100%
(assumes 2% of clients ignore TTLs: old JVMs, embedded devices, some ISPs)
```

| Record | Typical TTL |
|---|---|
| Endpoints behind health-checked failover | 30–60 s |
| Load balancer / CDN CNAMEs | 300 s |
| Stable records (MX, TXT, NS) | 3600 s – 1 day |

**Migration playbook:** lower the TTL to 60 s at least one old-TTL in advance (a 1-day TTL means lowering it a day before) → cut over → watch traffic drain from the old target (some clients never let go, so keep the old target up for a while) → raise the TTL again.

A managed provider like Route 53 charges per query, so short TTLs are a cost and load decision as well.

## 7. Scenario: The JVM DNS Cache

[`JvmDnsCache`](src/main/java/com/sysdesign/dns/jvm/JvmDnsCache.java):

```
networkaddress.cache.ttl          = unset (JDK default: 30 s)
networkaddress.cache.negative.ttl = 10 s
localhost resolves to [127.0.0.1, 0:0:0:0:0:0:0:1]
```

- `InetAddress` caches successful lookups for `networkaddress.cache.ttl` seconds. The default is 30 s, or **forever** when a security manager is installed (old app servers). It ignores the record's real TTL.
- Set it in `$JAVA_HOME/conf/security/java.security`, or with `Security.setProperty("networkaddress.cache.ttl", "10")` at startup before any lookup. The system property `-Dsun.net.inetaddr.ttl=10` also works.
- AWS recommends ≤ 60 s, so that clients follow RDS/Aurora failover, ELB IP changes and ElastiCache failover.
- Connection pools hide DNS changes too: a pooled connection to the old IP lives until it is closed. Set a maximum connection lifetime (HikariCP `maxLifetime`, HTTP client connection TTL) so clients eventually re-resolve.
- Since Java 18 (JEP 418) you can plug in a custom resolver with `InetAddressResolverProvider`, e.g. for tests or DNS over HTTPS.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| TTL | Short: fast failover and cutover; more queries, cost, latency on misses | Long: cheap and fast when cached; slow to change |
| Global routing | DNS (GeoDNS, latency): simple, cheap, works with anything | Anycast IP (Global Accelerator, Cloudflare): instant failover, one IP; more expensive, provider-specific |
| DNS provider | Managed (Route 53, Cloudflare): anycast, DDoS-hardened, health checks | Self-hosted (BIND, PowerDNS): full control; you own uptime and DDoS defense |
| Redundancy | One provider: simple | Two providers: survives a provider outage; keeping zones in sync is work |
| Service discovery | DNS-based: universal, no client library | Registry API (Eureka, Consul): instant updates, health and metadata; needs a client |

## 9. Anti-patterns

- **Long TTLs on records you may need to fail over**, discovered during the incident.
- **Hardcoding IPs** in configuration: they will change (cloud LBs change IPs routinely).
- **JVM cache forever** (or a pool that never recycles connections), so a failed-over database is never reconnected.
- **DNS as the only health mechanism** inside a region. Use an L4/L7 load balancer with fast health checks.
- **Single DNS provider for a business-critical domain** with no plan for its outage.
- **Querying a name before creating it,** which caches NXDOMAIN.
- **Forgetting about the apex:** `shop.com` cannot be a CNAME. Use ALIAS/ANAME or A records.
- **Ignoring dangling records:** a CNAME pointing to a deleted cloud resource can be claimed by an attacker (subdomain takeover).

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Resolve names | `InetAddress.getAllByName`, which honors the JVM cache |
| JVM DNS cache | `networkaddress.cache.ttl`, `networkaddress.cache.negative.ttl` in `java.security` |
| Custom resolver | `java.net.spi.InetAddressResolverProvider` (JDK 18+) |
| Reactive DNS | Netty `DnsNameResolver` (used by Reactor Netty / WebClient), which honors record TTLs |
| SRV/TXT lookups | JNDI DNS provider (`com.sun.jndi.dns`), dnsjava |
| Kubernetes discovery | Service DNS `name.namespace.svc.cluster.local`; headless services return pod IPs |
| Spring Cloud | Kubernetes discovery client, Consul DNS interface |
| Infrastructure as code | Terraform `aws_route53_record` with health checks and routing policies |
| Debugging | `dig +trace api.shop.com`, `dig @8.8.8.8 api.shop.com`, `nslookup`, `kubectl exec ... -- nslookup orders` |

## 11. Design Checklist

- [ ] TTLs chosen per record based on how fast it must change
- [ ] Failover records backed by health checks; worst-case failover time (detection + TTL) known and acceptable
- [ ] JVM `networkaddress.cache.ttl` set (≤ 60 s) and connection pools have a max lifetime
- [ ] Records created before first use; deleted records audited for dangling CNAMEs
- [ ] DNS provider redundancy decided for critical domains
- [ ] Migration runbook includes lowering TTLs ahead of time
- [ ] CAA records restrict which CAs can issue certificates
- [ ] Internal names resolved by an internal resolver (private hosted zones, CoreDNS)

## 12. Code Examples

| Package | Scenario |
|---|---|
| [`hierarchy`](src/main/java/com/sysdesign/dns/hierarchy) | Records, authoritative servers with delegation and NXDOMAIN, a sample root → TLD → zone network |
| [`resolver`](src/main/java/com/sysdesign/dns/resolver) | Caching recursive resolver: CNAME chains, delegation caching, negative caching |
| [`lb`](src/main/java/com/sysdesign/dns/lb) | Round robin, weighted, geo and failover routing with health checks and fail-open |
| [`ttl`](src/main/java/com/sysdesign/dns/ttl) | Query load vs failover time vs traffic still on the old IP |
| [`jvm`](src/main/java/com/sysdesign/dns/jvm) | JVM DNS cache settings and a real lookup |

### Run it

From `02-networking-and-apis/`:

```bash
mvn test -pl dns
java -cp dns/target/classes com.sysdesign.dns.DnsDemo
```

---

## 13. Interview Questions

1. **Walk through resolving `www.example.com`.**
   Browser, OS and JVM caches → recursive resolver → (cold) root → TLD → authoritative, following CNAMEs → answer cached at every layer for its TTL.

2. **Recursive vs authoritative DNS server?**
   The recursive resolver does the work for clients and caches. The authoritative server owns a zone and gives definitive answers but does not resolve other names.

3. **How would you fail over between two regions with DNS? How fast is it?**
   Failover (or latency) routing with health checks on each region's LB. Time = detection (e.g. 3 × 10 s checks) + TTL + clients that cache longer. Use 30–60 s TTLs, or anycast if you need faster.

4. **Why can't you put a CNAME at the zone apex, and what do you do?**
   The apex must hold SOA and NS records, and a CNAME cannot coexist with other records. Use your provider's ALIAS/ANAME or A records.

5. **What is the downside of DNS-based load balancing?**
   Coarse and slow to react: per resolver, cached for the TTL, no awareness of connections or load, and clients may ignore TTLs.

6. **A database failed over but the Java service keeps failing for minutes. Why?**
   The JVM DNS cache (or a cache-forever setting) and pooled connections still point to the old IP. Fix with a low `networkaddress.cache.ttl` and a connection max lifetime.

7. **What is negative caching and how can it bite you?**
   NXDOMAIN is cached for the SOA negative TTL. Query a name before creating it and clients keep getting "not found" after it exists.

8. **How does Kubernetes service discovery use DNS?**
   CoreDNS serves `svc.namespace.svc.cluster.local`. A ClusterIP service resolves to one virtual IP, while a headless service returns each pod IP (used by StatefulSets and client-side load balancing such as gRPC).

9. **How do you plan a zero-downtime DNS migration?**
   Lower TTLs one old-TTL in advance, run old and new targets in parallel, switch (maybe weighted 5% → 100%), monitor, keep the old target until traffic drains, then raise TTLs.

10. **What is anycast and how does it relate to DNS?**
    The same IP is announced from many locations and BGP routes users to the nearest one. Root servers and managed DNS providers use it for latency and DDoS resilience, and CDNs use it for edge IPs.

---

## 14. References

- RFC 1034 / 1035 (DNS concepts and specification), RFC 2308 (negative caching)
- Julia Evans, *How DNS works* (zine) and *Mess with DNS* (messwithdns.net)
- AWS docs, *Choosing a routing policy* (Route 53) and *Setting the JVM TTL for DNS name lookups*
- Oracle, *Java Networking Properties* (`networkaddress.cache.ttl`)
- JEP 418: Internet-Address Resolution SPI
- Kubernetes docs, *DNS for Services and Pods*

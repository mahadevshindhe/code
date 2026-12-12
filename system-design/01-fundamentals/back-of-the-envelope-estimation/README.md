# Back-of-the-Envelope Estimation

> Status: DONE · Module 01 – Fundamentals · Code: [`src/main/java/com/sysdesign/estimation`](src/main/java/com/sysdesign/estimation)

## 1. Concept

**Back-of-the-envelope estimation** is quick, approximate arithmetic that sizes a system: requests per second, storage, bandwidth, memory and servers. It uses round numbers and a few known reference values.

The goal is the right **order of magnitude**, not precision. The answer to "is this 100 req/s or 100,000 req/s?" decides between one server with PostgreSQL and a sharded, cached, multi-region architecture.

| Question the estimate answers | Design decision it drives |
|---|---|
| Peak QPS? | Number of app servers, whether one DB primary can keep up, need for caching |
| Read:write ratio? | Cache and read replicas (read-heavy) vs write-optimized stores, sharding, queues (write-heavy) |
| Storage per year? | Single DB vs sharding, object storage, archiving/tiering |
| Bandwidth? | CDN, compression, regional deployment |
| Hot data size? | Whether the cache fits in RAM, and how many cache nodes |
| Latency budget? | Synchronous vs async, number of network hops allowed |

---

## 2. Why It Matters for an Architect

- **Avoids over- and under-engineering.** Kafka, sharding and 20 microservices for 50 req/s is waste; one VM for 50,000 req/s is an outage.
- **Cost conversations.** "219 PB over 10 years" turns into a storage bill and a tiering strategy before anyone writes code.
- **Credibility.** Being able to say "that's about 12K req/s average, 35K at peak, so one PostgreSQL primary is fine for writes but reads need a cache" is what separates an architect from a diagram drawer, in interviews and in design reviews.
- **Sanity checks.** Estimates catch impossible requirements early ("p99 < 50 ms for users in India served from us-east-1" doesn't fit a 150 ms round trip).

---

## 3. Numbers to Memorize

### Powers of two and ten

| Power of 2 | Exact | Approx. | Unit |
|---|---|---|---|
| 2^10 | 1,024 | 10^3 (thousand) | KB |
| 2^20 | 1,048,576 | 10^6 (million) | MB |
| 2^30 | | 10^9 (billion) | GB |
| 2^40 | | 10^12 (trillion) | TB |
| 2^50 | | 10^15 | PB |

Use powers of ten for estimates; the 2.4% difference doesn't matter.

### Time

| Value | Use |
|---|---|
| 1 day = 86,400 s ≈ **10^5 s** | Per day → per second: divide by 10^5 |
| 1 month ≈ 2.5 × 10^6 s | |
| 1 year ≈ 3 × 10^7 s ≈ 400 days if you round generously | |

### Requests per day → per second

| Per day | Average per second |
|---|---|
| 1 M | ~12 |
| 10 M | ~115 |
| 100 M | ~1,150 |
| 1 B | ~11,600 |

**Shortcut: 1M/day ≈ 12/s.**

### Typical sizes

| Item | Size |
|---|---|
| UUID / long ID | 16 B / 8 B |
| Timestamp | 8 B |
| Tweet-like text post with metadata | ~0.5–1 KB |
| Short URL record | ~500 B |
| Chat message | ~100 B – 1 KB |
| JSON API response | 1–10 KB |
| Compressed photo (mobile) | 200 KB – 2 MB (+ thumbnails) |
| 1 minute of HD video | ~50–100 MB (several renditions for adaptive streaming) |
| Row in an RDBMS with indexes | 2–3× the raw data |

### Latency numbers

| Operation | Latency |
|---|---|
| L1 cache reference | 1 ns |
| Main memory reference | 100 ns |
| Compress 1 KB (LZ4/Snappy) | 2 µs |
| Read 1 MB sequentially from memory | 10 µs |
| SSD random read (NVMe) | 20 µs |
| Read 1 MB sequentially from SSD | 250 µs |
| Round trip in the same datacenter / Redis GET | 0.5 ms |
| Round trip across availability zones | 1–2 ms |
| Simple indexed DB query | 1–5 ms |
| HDD seek | 10 ms |
| Round trip India ↔ Europe/US | 150 ms |

What follows from them:
- Memory is ~100× faster than SSD, which is ~10–100× faster than the network across regions. **Avoid cross-region calls in the request path.**
- A request that makes 10 sequential DB calls spends at least 10–50 ms on I/O alone.
- Sequential I/O is much faster than random I/O. That's why log-structured stores (Kafka, LSM trees in Cassandra and RocksDB) write fast.
- Compress before sending over a WAN: compression costs microseconds, the network costs milliseconds.

### Rough capacity per node (order of magnitude; always load test)

| Component | Rough capacity |
|---|---|
| Spring Boot app instance, simple I/O-bound endpoint | 1K–5K req/s (more with virtual threads and a cache) |
| PostgreSQL/MySQL primary, simple indexed queries | 5K–20K QPS; writes lower (1K–10K/s) depending on disks and indexes |
| Redis single node | 100K+ ops/s |
| Kafka broker | 100K–1M messages/s (MB/s is the real limit) |
| Nginx / load balancer | 10K–100K+ req/s |
| Network card | 10–25 Gbps per server |

> **Code:** [`LatencyNumbers`](src/main/java/com/sysdesign/estimation/LatencyNumbers.java), [`Units`](src/main/java/com/sysdesign/estimation/Units.java)

---

## 4. The Method

Every estimate follows the same steps. Write the **assumptions** first and say them out loud; the interviewer or stakeholder can correct them before the math.

```
1. Users           DAU (daily active users); MAU × 20–50% if only MAU is known
2. Actions         writes/user/day, reads/user/day → read:write ratio
3. QPS             avg = per-day / 86,400;  peak = avg × peak factor (2–3×, 5–10× for events)
4. Storage         per day = writes/day × object size; total = per day × 365 × years × replication
5. Bandwidth       ingress = write QPS × object size; egress = read QPS × response size
6. Cache           20% of daily read volume (80/20 rule): hot set → memory needed
7. Servers         peak QPS / (QPS per server × target utilization), then add N+1 / N+2
8. Sanity check    does any single number exceed what one node can do? → that's where the design needs scale-out
```

> **Code:** [`CapacityEstimator`](src/main/java/com/sysdesign/estimation/CapacityEstimator.java) implements these steps; change the `Inputs` to estimate any system.

---

## 5. Worked Example 1: URL Shortener

**Assumptions:** 20M DAU; each creates 5 short URLs and follows 50 per day; 500 B per record; kept 5 years; replication ×3; peak 3× average; one app server handles 2,000 req/s; run at 60%.

| Metric | Calculation | Result |
|---|---|---|
| Writes/day | 20M × 5 | 100M |
| Reads/day | 20M × 50 | 1B (read:write **10:1**) |
| Write QPS | 100M / 86,400 | **~1.2K avg, 3.5K peak** |
| Read QPS | 1B / 86,400 | **~11.6K avg, 35K peak** |
| Storage/day | 100M × 500 B | 50 GB |
| Total storage | 50 GB × 365 × 5 × 3 | **~274 TB** (182.5B records) |
| Bandwidth | 11.6K × 500 B | ~46 Mbps out (small) |
| Cache | 20% × 1B × 500 B | **~100 GB** (a few Redis nodes) |
| App servers | 38K / (2,000 × 0.6) | **32** (+N+1) |

**What it tells the design:**
- Read-heavy, small objects → a **cache** in front of the redirect lookup absorbs most reads.
- 3.5K writes/s peak is manageable for one well-tuned primary, but **182B records / 274 TB** is not → a horizontally scalable key-value store (Cassandra/DynamoDB) or sharding by short code.
- 182B records need a code space of at least 182B: base62 with 7 characters gives 62^7 ≈ **3.5 trillion**. Enough.

---

## 6. Worked Example 2: Photo Sharing

**Assumptions:** 50M DAU; 1 in 5 users uploads one photo a day (2 MB incl. all resized versions); each user views 30 feed images (200 KB) a day; kept 10 years; ×3; peak 3×; 500 req/s per app server.

| Metric | Result |
|---|---|
| Uploads | 10M/day → **~116/s avg, ~350/s peak** |
| Image views | 1.5B/day → **~17K/s avg, ~52K/s peak** (read:write **150:1**) |
| Storage | **20 TB/day → ~219 PB** over 10 years with ×3 |
| Ingress | ~1.9 Gbps |
| Egress | **~28 Gbps average** (much more at peak) |
| Hot set | ~60 TB |
| App servers | ~175 if every image went through the app tier |

**What it tells the design:**
- 28+ Gbps egress and a 60 TB hot set → images **must** be served from a **CDN** backed by **object storage** (S3), never through the app servers. The app tier then handles only metadata and feed API calls, a much smaller number.
- 219 PB → **storage tiering** (hot SSD/standard → infrequent access → archive) and erasure coding instead of 3 full copies drive the cost.
- Uploads go **directly to object storage** with presigned URLs; resizing runs **async** on a queue.

---

## 7. Worked Example 3: Chat

**Assumptions:** 100M DAU; 40 messages sent and 40 received per user per day; 100 B per message; kept 1 year; ×3; peak 3×; 5,000 messages/s per server.

| Metric | Result |
|---|---|
| Messages | 4B/day → **~46K/s avg, ~139K/s peak** writes, the same again for deliveries |
| Storage | 400 GB/day → **~438 TB/year** with ×3 (1.5T messages) |
| Bandwidth | ~37 Mbps each way (small: messages are tiny) |
| Servers | ~93 at peak for message handling |

**What it tells the design:**
- **Write-heavy** (139K/s) → a write-optimized, horizontally partitioned store (Cassandra/ScyllaDB/HBase), partitioned by conversation ID.
- The real constraint isn't QPS but **concurrent connections**: if 10–20% of DAU are online at peak, that's 10–20M open WebSocket connections. At ~50–100K connections per server, that's **100–400 gateway servers**. This is the number to estimate for chat, and the estimator's QPS-based server count misses it. Always ask which resource is the real limit.

---

## 8. Common Pitfalls

| Pitfall | Fix |
|---|---|
| Sizing for the **average** | Size for **peak** (2–3× typical; 10× for flash sales, live events, New Year) |
| Forgetting **replication** and **indexes** | ×3 for replication, ×1.5–3 for indexes and overhead |
| Forgetting **metadata** next to media | Small per object, but billions of objects add up |
| Treating MB and Mb as the same | Bandwidth is in **bits** (×8) |
| False precision ("11,574.07 req/s") | Round: "~12K/s". Keep 1–2 significant figures |
| Not stating assumptions | Write them down first; they're the part people check |
| Estimating QPS when the bottleneck is connections, memory or IOPS | Ask which resource actually limits this system |
| Running servers at 100% | Divide by a target utilization of 60–70% (see [latency-vs-throughput](../latency-vs-throughput)) |
| Forgetting N+1 and failure domains | Add a spare per AZ; survive losing an AZ ([availability](../availability-and-reliability)) |
| Ignoring growth | Multiply by expected growth (e.g. 2× per year) for the planning horizon |

---

## 9. From Estimate to Design: Thresholds

Rough signals that the estimate points to a different architecture:

| If the estimate shows… | Consider |
|---|---|
| Reads > 10× writes | Cache (Module 04), read replicas, CDN |
| > ~5K writes/s sustained on one table | Batching, queues, sharding/partitioning, write-optimized store |
| Data > a few TB in one RDBMS, or > ~1B rows in a hot table | Partitioning, archiving, sharding, a distributed DB |
| Egress in Gbps | CDN, compression, regional deployments |
| Hot set > the RAM of a few nodes | Distributed cache with sharding; accept a lower hit ratio |
| Users on several continents with tight latency SLOs | Multi-region (Module 13) |
| Millions of concurrent connections | Dedicated connection gateway tier (Module 02) |

---

## 10. Java-Specific Estimates

| Resource | Estimate |
|---|---|
| Threads needed | Little's Law: QPS × latency (2,000 req/s × 50 ms = 100). Virtual threads remove the per-thread memory concern |
| Platform thread stack | ~0.5–1 MB each → 1,000 threads ≈ 1 GB of memory just for stacks |
| DB connections | Total across all pods = pods × `maximumPoolSize`; must stay below the DB's `max_connections` (PostgreSQL default 100) |
| Heap for an in-process cache | entries × (key + value + ~50–100 B object overhead) |
| Kafka partitions | target throughput / per-consumer throughput (e.g. 100 MB/s ÷ 10 MB/s = 10, round up for growth) |

Example: 32 app pods × HikariCP pool of 20 = **640 connections**, far above PostgreSQL's default 100. The estimate shows you need smaller pools, PgBouncer, or fewer pods. This mistake is common in autoscaled Spring Boot deployments.

---

## 11. Code Examples

| File | What it does |
|---|---|
| [`CapacityEstimator`](src/main/java/com/sysdesign/estimation/CapacityEstimator.java) | The 8-step method: inputs → QPS, storage, bandwidth, cache, servers |
| [`EstimationDemo`](src/main/java/com/sysdesign/estimation/EstimationDemo.java) | URL shortener, photo sharing and chat estimates; rules of thumb |
| [`LatencyNumbers`](src/main/java/com/sysdesign/estimation/LatencyNumbers.java) | Reference latencies, sortable |
| [`Units`](src/main/java/com/sysdesign/estimation/Units.java) | Human-readable bytes, bits/s and counts |

### Run it

From `01-fundamentals/`:

```bash
mvn test -pl back-of-the-envelope-estimation
java -cp back-of-the-envelope-estimation/target/classes com.sysdesign.estimation.EstimationDemo
```

To estimate your own system, add an `Inputs` constant in `EstimationDemo` and print its `report(...)`.

---

## 12. Practice Problems

Try these by hand first, then check with the estimator:

1. **News feed**: 300M DAU, each opens the feed 10 times/day (20 posts per load), posts once every 5 days (1 KB text + 30% with a 500 KB image). Peak QPS for feed reads? Storage per year for text and for images?
2. **Ride sharing**: 5M active drivers send a GPS location every 4 s. Location writes/s? If each update is 100 B and only the latest position is kept, how much memory for the live location index?
3. **Video streaming**: 10M concurrent viewers at 5 Mbps. Total egress? How many 25 Gbps CDN edge servers?
4. **Notification system**: 1B notifications/day, 80% sent between 9 a.m. and 9 p.m. Average and peak send rate?
5. **Logging platform**: 2,000 microservice pods, each writing 200 log lines/s at 500 B. Ingest bandwidth? Storage for 30 days with ×2 replication?

<details>
<summary>Answers (approximate)</summary>

1. Feed loads 3B/day ≈ 35K/s avg, ~100K/s peak. Posts 60M/day: text 60 GB/day ≈ 22 TB/year; images 18M × 500 KB = 9 TB/day ≈ 3.3 PB/year (before replication).
2. 5M / 4 s = **1.25M writes/s** → an in-memory geo index (Redis GEO, sharded by city). 5M × 100 B = 500 MB: memory is not the problem, write throughput is.
3. 10M × 5 Mbps = **50 Tbps** → ~2,000+ edge servers at 25 Gbps, before headroom. This is why video lives on CDNs.
4. Average ~11.6K/s; 800M in 12 h ≈ 18.5K/s; with spikes (campaign blasts) plan for **50–100K/s**, and use queues to smooth them.
5. 2,000 × 200 × 500 B = **200 MB/s** ≈ 1.6 Gbps; 17 TB/day → 30 days × 2 ≈ **1 PB** (before compression, often 5–10×).

</details>

---

## 13. Interview Questions

1. **How do you convert daily requests into QPS?**
   Divide by 86,400 (≈10^5): 1M/day ≈ 12/s. Then multiply by a peak factor of 2–3×.

2. **How do you estimate cache size?**
   Hot set ≈ 20% of the daily read volume × object size (80/20 rule), then check that it fits in RAM across a reasonable number of cache nodes.

3. **What is the read:write ratio, and why does it matter?**
   It decides whether to optimize for reads (cache, replicas, CDN, denormalization) or writes (partitioning, write-optimized stores, batching, queues).

4. **Your estimate says 200 TB. What do you do with that?**
   It doesn't fit one RDBMS comfortably → partition/shard, use a distributed or object store, tier cold data, and consider compression and retention policies.

5. **Why use 60–70% target utilization when sizing servers?**
   Latency rises sharply near full utilization (queueing), and you need headroom for failover (losing an AZ) and for traffic arriving before autoscaling reacts.

6. **What numbers would you estimate for a chat system that you wouldn't for a URL shortener?**
   Concurrent connections and memory per connection (WebSocket gateways), fan-out per message for group chats, and delivery to offline users.

7. **How many app servers for 50K peak req/s if one handles 2K req/s?**
   50K / (2K × 0.6) ≈ 42, plus N+1 per AZ. Then confirm with a load test, and check that the database can take the combined load.

---

## 14. References

- Alex Xu, *System Design Interview Vol. 1*, chapter 2 "Back-of-the-envelope Estimation"
- Jeff Dean, *Numbers Everyone Should Know* (LADIS 2009 keynote); interactive version: https://colin-scott.github.io/personal_website/research/interactive_latency.html
- Martin Kleppmann, *Designing Data-Intensive Applications*, chapter 1
- AWS Well-Architected Framework, *Performance Efficiency Pillar*
- HikariCP, *About Pool Sizing*: https://github.com/brettwooldridge/HikariCP/wiki/About-Pool-Sizing

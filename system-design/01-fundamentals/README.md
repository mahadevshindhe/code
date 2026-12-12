# Module 01 – Fundamentals

The vocabulary and math the rest of the course builds on. Each topic has detailed notes (`README.md`) and runnable Java 21 examples with JUnit 5 tests. The examples are plain Java with no external services, so they run anywhere.

| # | Topic | What you'll be able to do | Demo class |
|---|---|---|---|
| 1 | [Scalability](scalability) | Pick vertical vs horizontal scaling, make services stateless, scale reads and writes, find the bottleneck, reason with Amdahl's Law and the USL | `com.sysdesign.scalability.ScalabilityDemo` |
| 2 | [Latency vs Throughput](latency-vs-throughput) | Measure with percentiles, size pools with Little's Law, explain the utilization curve and tail amplification, apply batching, parallelism and hedging | `com.sysdesign.latency.LatencyDemo` |
| 3 | [CAP and PACELC](cap-and-pacelc) | Explain what happens during a partition (CP vs AP), configure quorums, weigh latency against consistency across regions | `com.sysdesign.cap.CapDemo` |
| 4 | [Consistency Models](consistency-models) | Choose a model per use case, implement session guarantees, detect conflicts with version vectors, merge with CRDTs, prevent lost updates | `com.sysdesign.consistency.ConsistencyDemo` |
| 5 | [Availability and Reliability](availability-and-reliability) | Calculate availability of composed systems, design redundancy and failover, retry safely, degrade gracefully, use SLOs and error budgets | `com.sysdesign.availability.AvailabilityDemo` |
| 6 | [Back-of-the-Envelope Estimation](back-of-the-envelope-estimation) | Turn user numbers into QPS, storage, bandwidth, cache and server counts, and into design decisions | `com.sysdesign.estimation.EstimationDemo` |

**Suggested order:** 6 → 1 → 2 → 5 → 3 → 4. Estimation gives you the numbers, scalability and latency explain how systems behave under them, and availability, CAP and consistency cover what happens when parts fail or disagree.

## Build and run

Requires JDK 21+ and Maven 3.9+. From this folder:

```bash
mvn test                                   # build all six topics and run every test
mvn test -pl cap-and-pacelc                # one topic only
java -cp scalability/target/classes com.sysdesign.scalability.ScalabilityDemo
```

Swap in any topic folder and demo class from the table above.

## Layout

```
01-fundamentals/
├── pom.xml                         # parent: Java 21, JUnit 5
└── <topic>/
    ├── README.md                   # notes: concept, scenarios, trade-offs, interview Q&A
    ├── pom.xml
    └── src/
        ├── main/java/com/sysdesign/<topic>/   # one package per scenario + a *Demo runner
        └── test/java/com/sysdesign/<topic>/   # JUnit tests for every scenario
```

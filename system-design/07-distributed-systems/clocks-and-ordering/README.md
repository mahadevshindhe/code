# Clocks and Ordering

> Status: DONE. Notes only, no runnable code.

## 1. Concept

On one machine "which came first?" has a simple answer. Across machines there is no shared clock: each runs at its own speed, and messages take unpredictable time. So distributed systems need explicit ways to order events.

### Two families of clocks

| | Physical clocks | Logical clocks |
|---|---|---|
| Measures | Seconds | Order of events |
| Good for | Timestamps for people, timeouts, TTLs | Deciding what came before what |
| Weakness | Differ between machines and can jump | Say nothing about real time |

### Physical clocks inside one machine

| | Time-of-day clock | Monotonic clock |
|---|---|---|
| Java | `System.currentTimeMillis()`, `Instant.now()` | `System.nanoTime()` |
| Meaning | Time since 1970 | Time since an arbitrary point |
| Can go backwards | **Yes**: NTP correction, VM restore, manual change | No |
| Compare across machines | Only approximately | **Never** |
| Use for | Displaying and storing dates | Durations, timeouts, rate limits |

### Why clocks disagree

- **Drift:** quartz runs slightly fast or slow. Google assumes up to 200 ppm, which is about 17 seconds a day without synchronization.
- **NTP** can keep machines within milliseconds on a good network, and does far worse when the network is congested or misconfigured. Its accuracy is limited by network delay.
- **Steps and slewing:** large errors are corrected with a jump, small ones by gradually adjusting speed.
- **Leap seconds** have caused outages; many cloud providers "smear" them over a day.
- **Pauses:** GC, VM migration or a suspended laptop can put any amount of time between reading a clock and using the value.

### Happens-before

Lamport (1978) defined order without clocks. Event *a* **happens before** *b* (a → b) if:

1. both are in the same process and *a* came first; or
2. *a* sends a message and *b* receives it; or
3. there is a chain: a → x and x → b.

If neither a → b nor b → a, they are **concurrent** (a ‖ b). Concurrent does not mean simultaneous; it means **neither could have known about the other**, so neither can have caused the other. This is a *partial* order: some pairs have no order.

## 2. Why It Matters for an Architect

- **"Last write wins" loses data silently,** and the machine with the fast clock keeps winning.
- **Many components use clocks without saying so:** leases, caches, token expiry, certificates, Cassandra writes, Snowflake ids.
- **Ordering costs something.** Total order needs a single leader or consensus. Often order *per entity* is enough, and that is cheap.
- **Debugging depends on it.** Sorting logs from several hosts by time can show an effect before its cause. Trace ids and parent spans record causality properly.

## 3. Scenario: A Write Lost to Clock Skew

Node B's clock is 50 ms behind node A's. Replicas resolve conflicts with last write wins.

| Real time | Event | Timestamp |
|---|---|---|
| 12:00:00.000 | Client writes `x = 1` through A | 12:00:00.000 |
| 12:00:00.020 | Client reads `x = 1`, writes `x = 2` through B | **11:59:59.970** |
| Later | Replicas compare timestamps | `x = 1` wins; the newer write is gone |

No error appears anywhere. Better options: let one leader order writes per key, use a compare-and-set or version column, or use version vectors and resolve conflicts explicitly.

## 4. Scenario: Lamport Clocks

Each process keeps a counter `L`:

- before each local event or send: `L = L + 1`, and attach `L` to messages;
- on receiving a message with `Lm`: `L = max(L, Lm) + 1`.

```
P1:  a(1) ── b(2) ─────┐ m1
                       ▼
P2:                  c(3) ── d(4) ─────┐ m2
                                       ▼
P3:  e(1) ────────────────────────── f(5)
```

**Guarantee:** if a → b then L(a) < L(b).

**The reverse is not true.** L(e) = 1 < L(b) = 2, but e and b are concurrent. A Lamport clock **cannot detect concurrency**.

Adding the process id as a tie-breaker, `(L, processId)`, gives a **total order** that respects causality. All nodes sort the same way, although the order of concurrent events is arbitrary.

A total order seen afterwards is not enough to decide *now*: on seeing timestamp 5, a node does not know whether an event with timestamp 4 is still on its way. Deciding immediately (as a unique username requires) needs total order broadcast, which is equivalent to [consensus](../consensus-raft).

## 5. Scenario: Vector Clocks

Each process keeps one counter **per process**. On a local event or send, increment your own entry. On receive, take the maximum of each entry, then increment your own.

The same events, as `[P1, P2, P3]`:

| Event | Vector | Compared with e = `[0,0,1]` |
|---|---|---|
| a | `[1,0,0]` | concurrent |
| b (sends m1) | `[2,0,0]` | concurrent |
| c (receives m1) | `[2,1,0]` | concurrent |
| d (sends m2) | `[2,2,0]` | concurrent |
| f (receives m2) | `[2,2,2]` | e → f |

**Comparison:** V(a) < V(b) when every entry is ≤ and at least one is <. If each has some larger entry, the events are concurrent. So **a → b if and only if V(a) < V(b)**, which a Lamport clock cannot provide.

| | Lamport | Vector |
|---|---|---|
| Size | One number | One number per process |
| a → b implies smaller | Yes | Yes |
| Smaller implies a → b | No | **Yes** |
| Detects concurrency | No | **Yes** |

**Cost:** size grows with the number of participants, so systems usually track servers rather than clients and prune old entries.

**Version vectors** use the same idea for versions of *data* on replicas rather than events. They tell a database whether one version replaces another or the two conflict and must be merged. Runnable code: [`VersionVector`](../../01-fundamentals/consistency-models/src/main/java/com/sysdesign/consistency/vectorclock/VersionVector.java) in [Consistency Models](../../01-fundamentals/consistency-models). The original Dynamo paper used this approach; Cassandra chose per-cell timestamps with last write wins instead.

## 6. Scenario: Hybrid Logical Clocks

Lamport timestamps have no relation to real time, so "as of 10:00" is impossible. A **hybrid logical clock** (HLC) combines physical milliseconds with a small counter. It respects causality like a Lamport clock and stays close to wall-clock time. CockroachDB and YugabyteDB use HLCs, and MongoDB's cluster time is a close relative.

```java
import java.util.function.LongSupplier;

public final class HybridLogicalClock {
    public record Timestamp(long millis, int counter) implements Comparable<Timestamp> {
        @Override
        public int compareTo(Timestamp o) {
            int byTime = Long.compare(millis, o.millis);
            return byTime != 0 ? byTime : Integer.compare(counter, o.counter);
        }
    }

    private final LongSupplier physicalClock;      // System::currentTimeMillis in production
    private Timestamp last = new Timestamp(0, 0);

    public HybridLogicalClock(LongSupplier physicalClock) {
        this.physicalClock = physicalClock;
    }

    /** Local event or send. Never goes backwards, even if the physical clock does. */
    public synchronized Timestamp tick() {
        last = next(last);
        return last;
    }

    /** Receive: the result is later than both the message and everything seen locally. */
    public synchronized Timestamp receive(Timestamp remote) {
        last = next(last.compareTo(remote) >= 0 ? last : remote);
        return last;
    }

    private Timestamp next(Timestamp latest) {
        long now = physicalClock.getAsLong();
        return now > latest.millis() ? new Timestamp(now, 0) : new Timestamp(latest.millis(), latest.counter() + 1);
    }
}
```

In production, reject remote timestamps too far in the future, or one broken clock drags every node forward. CockroachDB's default maximum offset is 500 ms, and a node that drifts too far shuts itself down.

### TrueTime

Google Spanner takes the other route and makes physical clocks trustworthy. GPS receivers and atomic clocks let the API return an **interval** `[earliest, latest]` guaranteed to contain the true time, typically a few milliseconds wide. Before making a commit visible, Spanner **waits** until its timestamp is certainly in the past (*commit wait*). Any transaction that starts afterwards therefore gets a higher timestamp, which gives external consistency. The cost is a short wait per write and special hardware.

## 7. Choosing an Ordering Mechanism

| You need | Use |
|---|---|
| Order of changes to one entity | Version number or sequence per entity; single writer |
| Order of events per key | Kafka partition keyed by entity id |
| Detect conflicting concurrent updates | Version vectors, or a compare-and-set on a version |
| Never show a reply before its question | Causal consistency: pass the parent's id or version |
| Any consistent total order | Lamport timestamp + node id |
| Total order that you can act on immediately | One leader, or consensus |
| Snapshots "as of" a time across shards | HLC or TrueTime (use a database that has it) |
| Measure elapsed time | Monotonic clock |
| Show a time to a person | Time-of-day clock, stored in UTC |

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Conflict handling | Last write wins: simple, loses data | Version vectors: nothing lost, the application must merge |
| Scope of order | Per key: parallel, scales | Global: simple to reason about, one bottleneck |
| Clock | Logical: causal order, no real time | Physical: meaningful times, uncertain order |
| Trust in time | Tight synchronization (TrueTime, cloud time services): strong guarantees, infrastructure | HLC: ordinary hardware, must handle uncertainty |

## 9. Anti-patterns

- **Measuring durations with `currentTimeMillis()`.** A correction can make them negative or enormous.
- **Comparing `System.nanoTime()` values** from different JVMs.
- **Ordering events from different hosts by timestamp** where correctness depends on it.
- **Last write wins** for carts, counters or balances.
- **Judging expiry with two different clocks,** for example the application writes `expires_at` and the database compares it.
- **Global ordering "just in case".** It limits throughput to one partition or leader.
- **`LocalDateTime.now()`** for event times: there is no time zone, and it jumps with daylight saving.
- **Running without monitoring clock offset.**

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Timestamps | `Instant.now(clock)` with an injected `java.time.Clock`, so tests can control time |
| Durations | `System.nanoTime()`, Micrometer `Timer` |
| Order per entity | JPA `@Version`; an aggregate version inside events |
| Order per key | Kafka record key; RabbitMQ single active consumer |
| Causal reads | MongoDB causally consistent `ClientSession` |
| Causality in logs | Micrometer Tracing / OpenTelemetry trace and span ids |
| Clock synchronization | `chrony`; cloud time services (Amazon Time Sync, with ClockBound for error bounds) |

```java
// Correct: compare the DIFFERENCE of nanoTime values, which is safe even if the counter overflows.
long start = System.nanoTime();
long budget = Duration.ofSeconds(2).toNanos();
while (System.nanoTime() - start < budget) {
    if (tryOnce()) {          // blocks or backs off internally
        return;
    }
}
throw new TimeoutException();
```

## 11. Design Checklist

- [ ] Every ordering assumption written down, with its scope (per entity, per key or global)
- [ ] No correctness rule depends on comparing clocks of different machines
- [ ] Durations and timeouts use the monotonic clock
- [ ] Conflict policy chosen per data type; last write wins only where losing a write is fine
- [ ] Events carry an entity version as well as a timestamp
- [ ] Timestamps stored in UTC as instants
- [ ] Clock offset monitored and alerted on
- [ ] `Clock` injected, and tests include a clock that moves backwards

---

## 12. Interview Questions

1. **Why can't you order events by timestamp across servers?**
   Clocks drift and are corrected, so a later event can carry an earlier timestamp. The error can easily exceed the gap between the events.

2. **What does happens-before mean?**
   *a* happens before *b* if it came earlier in the same process, was the send of a message received by *b*, or is linked through a chain of these. If neither happens before the other, they are concurrent.

3. **Lamport vs vector clocks?**
   A Lamport clock is one counter: it respects causality but cannot show that two events are concurrent. A vector clock has one counter per process and can, at the cost of size.

4. **If L(a) < L(b), did a happen before b?**
   Not necessarily; they may be concurrent. You can only conclude that b did not happen before a.

5. **Monotonic vs time-of-day clock?**
   Monotonic never goes backwards and is for durations on one machine. Time-of-day represents calendar time and can jump.

6. **What is wrong with last write wins?**
   One of two concurrent writes is dropped without notice, and clock skew can discard the newer one.

7. **What is a hybrid logical clock?**
   Physical milliseconds plus a counter: ordered like a Lamport clock, close to real time, and compact.

8. **How does Spanner use time?**
   TrueTime returns an interval containing the true time. Spanner waits out the uncertainty before making a commit visible, so timestamp order matches real-time order.

9. **How do you keep events in order in Kafka?**
   Use the entity id as the key so that its events share a partition, and include a version so that consumers can detect repeats and gaps. There is no order across partitions.

---

## 13. References

- Leslie Lamport, *Time, Clocks, and the Ordering of Events in a Distributed System* (CACM 1978)
- Colin Fidge (1988) and Friedemann Mattern (1989): vector clocks
- Kulkarni et al., *Logical Physical Clocks and Consistent Snapshots in Globally Distributed Databases* (2014): HLC
- Corbett et al., *Spanner: Google's Globally-Distributed Database* (OSDI 2012)
- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 8 (Unreliable Clocks) and ch. 9 (Ordering Guarantees)
- Justin Sheehy, *There is No Now* (ACM Queue, 2015)
- Cockroach Labs blog, *Living Without Atomic Clocks*

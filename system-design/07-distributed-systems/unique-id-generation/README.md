# Unique ID Generation

> Status: DONE. Notes only, no runnable code.

## 1. Concept

One database can hand out ids with auto-increment. With many shards, services or offline clients, several machines must create ids **at the same time without colliding**, preferably without asking each other.

### What you might want from an id

| Property | Why |
|---|---|
| **Unique** | Required; decide the scope (table, system, worldwide) |
| **No coordination** | Faster, and no dependency to fail |
| **Roughly time-sorted** | New rows go to the end of the index; newest-first queries are cheap |
| **Small** | It is copied into every index and foreign key: 8 vs 16 bytes adds up |
| **Not guessable** | Public ids should not reveal volume or allow enumeration |
| **Gap-free** | Only for legal numbering such as invoices; expensive |

No scheme gives all of them. In particular, sortable ids reveal their creation time or order, and gap-free ids need coordination.

### Options at a glance

| Scheme | Size | Sorted | Coordination | Notes |
|---|---|---|---|---|
| **DB sequence / auto-increment** | 8 bytes | Yes | One database | Simplest; guessable |
| **Hi/Lo, segments** | 8 bytes | Roughly | One call per block | Gaps after restarts |
| **Ticket server** | 8 bytes | Roughly | Every id | Needs two servers to avoid a SPOF |
| **UUIDv4** | 16 bytes | No | None | 122 random bits; poor index locality |
| **UUIDv7** | 16 bytes | Yes (ms) | None | Standard (RFC 9562); good default |
| **ULID** | 16 bytes | Yes (ms) | None | 26-character text; not an RFC |
| **Snowflake** | 8 bytes | Yes (ms) | Worker id only | Needs unique worker ids and a sane clock |
| **MongoDB ObjectId** | 12 bytes | Yes (s) | None | 4-byte seconds + 5-byte random + 3-byte counter |

## 2. Why It Matters for an Architect

- **Ids are nearly permanent.** They spread into other services, URLs, logs and partner systems, so changing the type later is a large migration.
- **Random ids slow down big B-tree tables.** Inserts land on random pages, causing page splits and cache misses. MySQL/InnoDB suffers most because rows are stored in primary key order; PostgreSQL also sees more index and WAL traffic.
- **Increasing ids can create a hotspot** in range-partitioned stores (HBase, Spanner, CockroachDB): every insert hits the last partition. There, random or hashed keys are better.
- **Sequential public ids leak business data.** Someone who orders twice can estimate your daily volume.
- **An unguessable id is not access control.** Always check permissions.

## 3. Scenario: UUIDs

```
UUIDv4: xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx        122 random bits
UUIDv7: tttttttt-tttt-7rrr-yrrr-rrrrrrrrrrrr        48-bit Unix ms + 74 bits random (or counter)
```

**Collision risk:** with 122 random bits you need about 2.7 × 10¹⁸ UUIDs for a 50% chance of one collision. In practice, collisions come from broken random sources, not chance. UUIDv7 has fewer random bits, but a collision must also happen within the same millisecond.

| Version | Based on | Use |
|---|---|---|
| v1 / v6 | Time + node id | Legacy; v1 can expose the MAC address. v6 is the sortable form |
| v3 / v5 | Hash of a namespace + name (MD5 / SHA-1) | Same input gives the same id: useful for idempotent imports |
| **v4** | Random | Ids that must not reveal time |
| **v7** | Time + random | **Default for database keys** |

**Store UUIDs in a native type:** `uuid` in PostgreSQL or `BINARY(16)` in MySQL. As `CHAR(36)` each takes more than twice the space in every index.

## 4. Scenario: Snowflake

Twitter's layout for a 64-bit id:

```
 0 │ 41 bits: ms since custom epoch │ 10 bits: worker │ 12 bits: sequence
 ▲
 sign bit, always 0
```

| Part | Capacity |
|---|---|
| 41-bit timestamp | about 69 years from the chosen epoch |
| 10-bit worker id | 1,024 generators |
| 12-bit sequence | 4,096 ids per ms per worker, about 4 million per second |

```java
import java.time.Instant;

public final class SnowflakeIdGenerator {
    private static final long EPOCH = Instant.parse("2025-01-01T00:00:00Z").toEpochMilli(); // never change
    private static final int WORKER_BITS = 10;
    private static final int SEQUENCE_BITS = 12;
    private static final long MAX_SEQUENCE = (1L << SEQUENCE_BITS) - 1;

    private final long workerId;
    private long lastMillis = -1;
    private long sequence;

    public SnowflakeIdGenerator(long workerId) {
        if (workerId < 0 || workerId >= (1L << WORKER_BITS)) {
            throw new IllegalArgumentException("workerId out of range: " + workerId);
        }
        this.workerId = workerId;
    }

    public synchronized long nextId() {
        long now = System.currentTimeMillis();
        if (now < lastMillis) {     // clock moved back: refusing is safer than issuing duplicates
            throw new IllegalStateException("Clock moved back by " + (lastMillis - now) + " ms");
        }
        if (now == lastMillis) {
            sequence = (sequence + 1) & MAX_SEQUENCE;
            if (sequence == 0) {    // 4096 ids used in this millisecond: wait for the next one
                while (now <= lastMillis) {
                    Thread.onSpinWait();
                    now = System.currentTimeMillis();
                }
            }
        } else {
            sequence = 0;
        }
        lastMillis = now;
        return ((now - EPOCH) << (WORKER_BITS + SEQUENCE_BITS)) | (workerId << SEQUENCE_BITS) | sequence;
    }
}
```

### Its two weak points

**1. The clock can move backwards** (NTP step, VM restore). Options: wait out small steps, fail on large ones, or keep counting from `lastMillis` as a logical clock. The code above protects one running process; after a restart `lastMillis` is forgotten, so persist the last timestamp or wait at startup for longer than the largest step you expect.

**2. Worker ids must be unique.** Two generators with the same worker id will produce duplicates.

| Assignment | Suitability |
|---|---|
| Configuration per host | Works for a few fixed servers |
| Kubernetes StatefulSet ordinal (`app-3` → 3) | Simple and reliable within one cluster |
| Lease in a database, etcd or ZooKeeper | Works with autoscaling; the instance must stop generating if it loses the lease |
| Hash of IP or MAC | **Avoid:** with 1,024 slots, 38 instances already have about a 50% chance of a clash |

### Variants

| Variant | Change |
|---|---|
| **Instagram** | 41-bit time, 13-bit shard id, 10-bit sequence, generated inside PostgreSQL; the id tells you the shard |
| **Sonyflake** | 39-bit time in 10 ms units, 8-bit sequence, 16-bit machine: longer life and more machines, slower per machine |
| **TSID** | 42-bit time + 22 bits split between node and counter; common in Java libraries |

## 5. Scenario: Blocks From a Database

**Hi/Lo and segments:** reserve a range in one call and hand it out from memory.

```sql
CREATE SEQUENCE order_seq INCREMENT BY 50;     -- each nextval reserves 50 ids
```

With an increment of 50, the database is called about once per 50 inserts. This is Hibernate's pooled optimizer, and 50 is the JPA default for `allocationSize`. **`allocationSize` must match the sequence's `INCREMENT BY`.** Ids reserved but unused at shutdown are lost, which is harmless.

Meituan's **Leaf** does this with large segments and loads the next one before the current runs out, so a short database outage goes unnoticed.

**Ticket servers (Flickr):** two databases with auto-increment step 2, one issuing odd and the other even ids. Ids are unique and the service survives one failure, but every id costs a call.

**Gap-free numbers:** sequences leave gaps, because rolled-back transactions do not return their number. For legal invoice numbering, increment a counter row **in the same transaction** as the invoice. This allows one invoice at a time per series, so use a separate series per legal entity, and keep the number separate from the primary key.

## 6. Scenario: Ids in Public APIs

- **JavaScript loses precision above 2⁵³ − 1.** Snowflake ids soon exceed it, so `1234567890123456789` arrives as `1234567890123456800`. **Send 64-bit ids as JSON strings.**
- **Internal and external ids can differ:** a `BIGINT` primary key for joins and a random public id (UUIDv4 or NanoID) with a unique index for URLs.
- **Type prefixes** (`cus_…`, as Stripe does) make logs readable and stop an id being used for the wrong type.
- **Secrets are not ids.** Password reset links and API keys need at least 128 random bits from `SecureRandom`, the ability to expire or be revoked, and hashed storage. Never use UUIDv7, ULID or Snowflake for them.

## 7. Choosing

```
One database, ids not public?                       → sequence (BIGINT)
Several writers, 16 bytes acceptable?               → UUIDv7
Must not reveal creation time?                      → UUIDv4 (perhaps beside an internal BIGINT)
64 bits needed, high volume, stable worker ids?     → Snowflake / TSID
Same input must give the same id?                   → UUIDv5
Legal numbering without gaps?                       → counter row in the same transaction
```

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Size | 64-bit: compact, needs coordination | 128-bit: no coordination, larger indexes |
| Order | Time-sorted: good B-tree locality, reveals time, hotspots in range-partitioned stores | Random: spreads load, poor locality |
| Where generated | Application: id known before insert, easy batching | Database: simple, one authority, needs a round trip |
| Key exposure | One id: simple | Internal + public: safer, an extra column and index |

## 9. Anti-patterns

- **`MAX(id) + 1`:** two concurrent inserts get the same number.
- **Bare timestamps as ids:** they collide under load.
- **`java.util.Random`** for ids or tokens: predictable, and only a 48-bit seed.
- **Worker ids from a hash,** or baked into a container image.
- **Changing the Snowflake epoch** or bit layout after release.
- **Treating time-sorted ids as exact order.** Clocks differ between machines, so order is approximate ([Clocks and Ordering](../clocks-and-ordering)).
- **Polling with `id > lastSeen`** and assuming nothing is missed: a transaction with a lower id can commit later, even with a plain sequence.
- **UUIDs stored as text.**

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| UUIDv4 | `UUID.randomUUID()` (cryptographically strong) |
| UUIDv7 | `java-uuid-generator` (`Generators.timeBasedEpochGenerator()`), `uuid-creator`; `uuidv7()` in PostgreSQL 18. Built-in JDK support depends on your version |
| JPA with sequences | `@GeneratedValue(strategy = SEQUENCE)` + `@SequenceGenerator(allocationSize = 50)` |
| JPA with UUIDs | `@GeneratedValue(strategy = GenerationType.UUID)` (random); Hibernate `@UuidGenerator` for time-based styles |
| TSID | `tsid-creator`, Hypersistence TSID |
| ULID | `ulid-creator` |
| Secrets | `SecureRandom` + `Base64.getUrlEncoder().withoutPadding()` |

```java
@Entity
public class PurchaseOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "order_seq")
    @SequenceGenerator(name = "order_seq", sequenceName = "order_seq", allocationSize = 50)
    private Long id;                                        // joins and foreign keys

    @Column(nullable = false, unique = true, updatable = false)
    private UUID publicId = UUID.randomUUID();              // URLs and partners
}
```

- **Avoid `GenerationType.IDENTITY` for bulk inserts:** Hibernate must read each id back, which disables JDBC insert batching ([JPA / Hibernate Performance](../../05-databases/jpa-hibernate-performance)).
- **Ids assigned in the application** make Spring Data treat a new entity as existing, so `save()` issues an extra `SELECT`. Implement `Persistable` or add a `@Version` field of a wrapper type.

## 11. Design Checklist

- [ ] Scope of uniqueness and expected volume written down
- [ ] Type chosen with index size and insert pattern in mind
- [ ] Hotspot risk checked for the target database
- [ ] Public ids do not reveal volume, or that is accepted
- [ ] 64-bit ids sent as strings in JSON
- [ ] Snowflake: worker id assignment, clock rollback and epoch documented
- [ ] Unique constraint in the database regardless of the generator
- [ ] Tokens and secrets generated separately with `SecureRandom`

---

## 12. Interview Questions

1. **Why not auto-increment in a sharded database?**
   Each shard would issue the same numbers. Different offsets per shard work, but adding shards becomes awkward and the ids are guessable.

2. **UUIDv4 vs UUIDv7 as a primary key?**
   v7 begins with a timestamp, so inserts go to the end of the index and cause fewer page splits. v4 reveals nothing about time but scatters inserts.

3. **Explain the Snowflake layout.**
   41 bits of milliseconds, 10 bits of worker id and 12 bits of sequence in a 64-bit number: sortable, compact, and up to 4,096 ids per millisecond per worker.

4. **What if the clock goes backwards?**
   The generator could repeat ids. Wait for small steps, refuse for large ones, and never generate with a timestamp lower than the last one used.

5. **How do you assign worker ids in Kubernetes?**
   StatefulSet ordinals, or leases in a shared store. Not a hash of the pod IP.

6. **Are Snowflake ids strictly ordered?**
   Within one worker, yes. Across workers only roughly, depending on clock differences.

7. **How do you produce invoice numbers without gaps?**
   A counter row per series, incremented in the invoice's transaction. Sequences do not work because rollbacks leave gaps.

8. **Why do large ids break in the browser?**
   JavaScript numbers are doubles and represent every integer exactly only up to 2⁵³ − 1. Send ids as strings.

9. **Generate ids for 100,000 orders per second across 50 services.**
   Snowflake or TSID if 64 bits matter (one worker alone can produce about 4 million per second); UUIDv7 if you prefer not to manage worker ids.

---

## 13. References

- RFC 9562, *Universally Unique IDentifiers (UUIDs)* (2024), which replaces RFC 4122
- Twitter Engineering, *Announcing Snowflake* (2010)
- Instagram Engineering, *Sharding & IDs at Instagram* (2012)
- Flickr, *Ticket Servers: Distributed Unique Primary Keys on the Cheap* (2010)
- Meituan, *Leaf* (distributed id generation)
- ULID specification (github.com/ulid/spec)
- Alex Xu, *System Design Interview*, the unique ID generator chapter

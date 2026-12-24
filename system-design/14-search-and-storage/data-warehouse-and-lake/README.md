# Data Warehouse and Lake

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

Your application database answers *"what is order 42?"*. The business asks *"how did revenue per region develop over three years?"*. The second question reads millions of rows but few columns, and it needs a different kind of system.

| | OLTP (application database) | OLAP (analytics) |
|---|---|---|
| Typical query | Read or write a few rows by key | Aggregate millions of rows |
| Data | Current state | History |
| Layout | Row by row | Column by column |
| Model | Normalised | Star schema / wide tables |
| Users | Many, milliseconds | Few, seconds |

Three places to keep analytical data:

- **Data warehouse** (Snowflake, BigQuery, Redshift): structured, modelled tables with a fast SQL engine. The schema is applied when data is written.
- **Data lake:** files of any kind on cheap [object storage](../blob-storage). The schema is applied when data is read. Without discipline it becomes a "data swamp".
- **Lakehouse:** a lake whose files are managed by a **table format** (Apache Iceberg, Delta Lake, Hudi), which adds transactions, schema evolution and time travel. Many engines can share the same tables.

```mermaid
flowchart LR
    subgraph src[Sources]
        db[(Service databases)]
        ev[[Kafka events]]
        saas[SaaS APIs]
    end
    subgraph store["Lakehouse on object storage"]
        b["Bronze<br/>raw, as received"] --> s["Silver<br/>cleaned, deduplicated,<br/>typed"] --> g["Gold<br/>star schema,<br/>business metrics"]
    end
    db -->|CDC| b
    ev -->|stream| b
    saas -->|batch| b
    g --> bi[Dashboards]
    g --> wh[Warehouse / SQL engine]
    s --> ml[ML training]
```

## 2. Why It Matters for an Architect

- **Protect production.** One analyst's full-table join on the primary database can slow down checkout. Move analytics elsewhere.
- **Storage and compute scale separately.** Data sits on cheap object storage; query clusters start and stop on demand.
- **Data layout decides the bill.** Many engines charge per byte scanned. The scenarios below read 98 times fewer bytes for the same data, without a faster machine.
- **Data is an interface.** If reports read a service's internal tables, a column rename breaks finance. Publish agreed schemas (data contracts).
- **Privacy follows the copies.** Erasure requests (GDPR) must also reach the lake, its old snapshots and its backups.

## 3. Scenario: Row vs Column Storage

[`ColumnarFile`](src/main/java/com/sysdesign/warehouse/ColumnarFile.java) runs `SUM(cents) GROUP BY region` over 30,000 sales:

| Read path | Bytes read |
|---|---|
| Row store, full scan | 1,182,280 |
| Column store, whole month (3 of 5 columns) | 361,410 |
| Column store, one day | 12,047 |

```
Row layout: every row is read completely
  [day|customer|region|product|cents] [day|customer|region|product|cents] [day|customer|...

Parquet-style layout: row groups, and inside them one chunk per column
                         day      customer   region   product    cents
  group 1 (day 1..1)   [ skip ]  [ skip ]  [ skip ]  [ skip ]  [ skip ]   min/max: cannot match
  group 2 (day 2..2)   [ READ ]  [ skip ]  [ READ ]  [ skip ]  [ READ ]   only 3 columns needed
  group 3 (day 3..3)   [ skip ]  [ skip ]  [ skip ]  [ skip ]  [ skip ]   min/max: cannot match

  SELECT region, SUM(cents) ... WHERE day = 2 GROUP BY region
```

Three effects add up:

1. **Projection:** only the columns the query names are read, so avoid `SELECT *`.
2. **Compression:** similar values sit together. [`RunLengthColumn`](src/main/java/com/sysdesign/warehouse/RunLengthColumn.java) stores the sorted `region` column as a few (value, count) runs.
3. **Statistics:** min/max per row group prove that a group cannot match, so it is skipped.

The price: updating a single row means rewriting a file, so columnar stores are poor OLTP databases.

## 4. Scenario: Data Layout Decides Cost

The same rows, the same query (one day), the same answer:

| Order in the file | Row groups read | Bytes read |
|---|---|---|
| Sorted by day | 1 of 30 | 12,047 |
| Shuffled | 30 of 30 | 540,250 |

When shuffled, every group contains every day, so min/max statistics skip nothing, and the region column no longer compresses into runs. **Sort or cluster by the columns people filter on.**

## 5. Scenario: Star Schema and Slowly Changing Dimensions

A star schema has a central **fact** table (events with numbers) surrounded by **dimension** tables (the who, what, where).

```mermaid
erDiagram
    DIM_DATE ||--o{ FACT_SALES : "on day"
    DIM_CUSTOMER ||--o{ FACT_SALES : "bought by"
    DIM_PRODUCT ||--o{ FACT_SALES : "contains"
    FACT_SALES {
        int date_key FK
        int customer_key FK
        int product_key FK
        int quantity
        long cents
    }
    DIM_CUSTOMER {
        int customer_key PK "surrogate key"
        string customer_id "business key"
        string region
        date valid_from
        date valid_to
    }
    DIM_PRODUCT {
        int product_key PK
        string name
        string category
    }
    DIM_DATE {
        int date_key PK
        date day
        int fiscal_quarter
    }
```

First fix the **grain**: "one row per order line". Mixing grains in one fact table produces double counting.

Dimensions change over time. Ann moves from EMEA to NA on 15 December. Which region gets her sale of 10 December?

- **Type 1 (overwrite):** all her past sales move to NA, and last month's report changes.
- **Type 2 (new row):** [`CustomerDimension`](src/main/java/com/sysdesign/warehouse/CustomerDimension.java) closes the old row and adds a new one with its own surrogate key. The 10 December sale stays in EMEA, the 20 December sale counts for NA.

Validity intervals are half-open (`from` inclusive, `to` exclusive), so every day matches exactly one row.

## 6. Scenario: Partition Pruning and Small Files

[`LakeTable`](src/main/java/com/sysdesign/warehouse/LakeTable.java) stores one directory per day. A query for one day skips the other 29 days without opening a file.

Ten small loads create ten files per day. The query opens 10 files and skips 290; after **compaction** of that day it opens 1 file with the same 1,000 rows. Streaming ingestion creates this **small-file problem** constantly: each file costs a request, a footer read and planning time. Aim for files of roughly 128 MB to 1 GB.

Partition by a column that is filtered often and has few values, usually the date. Partitioning by `customer_id` creates millions of tiny files; use bucketing or clustering for that.

## 7. Scenario: Snapshots and Concurrent Commits

A table format keeps a list of **snapshots**, each naming exactly the files that make up the table. A writer adds new files and then atomically switches the pointer.

```mermaid
flowchart LR
    cat["Catalog<br/>current = S3"] --> s3
    s1["S1: append"] --> f1[file 1]
    s2["S2: append"] --> f1
    s2 --> f2[file 2]
    s3["S3: compaction"] --> f3["file 3<br/>= 1 + 2"]
    tt([time travel]) -.-> s1
```

- Readers see a complete snapshot, never half a write.
- **Time travel:** snapshot 1 still returns 1 row after a second append. Useful for audits, reproducible ML training and undoing a bad load.
- **Optimistic concurrency:** a compaction based on snapshot 1 fails with `commit conflict` because snapshot 2 exists by then. It must re-read and retry:

```mermaid
sequenceDiagram
    participant C as Compaction job
    participant T as Catalog
    participant A as Append job
    C->>T: read current = S1
    A->>T: commit S2 (based on S1)
    T-->>A: ok
    C->>T: commit (based on S1)
    T-->>C: conflict: current is S2
    C->>T: re-read S2, redo, commit S3
    T-->>C: ok
```

Old snapshots keep old files alive. Expire them regularly, both for cost and because **deleted personal data survives in them**.

## 8. Loading Data

| Choice | Meaning | Use when |
|---|---|---|
| **ETL** | Transform before loading | Sensitive data must be removed first; limited target compute |
| **ELT** | Load raw, transform inside (dbt, Spark SQL) | The default today: raw data stays available for reprocessing |
| **Batch** | Hourly or nightly | Reports; simplest and cheapest |
| **CDC / streaming** | Continuous, from the database log (Debezium, Flink) | Freshness in minutes matters |

Make every load **idempotent**: overwrite a whole partition or `MERGE` on a key, so that re-running a failed job does not double the revenue. Plan for late events (reprocess the last few days) and for backfills.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Warehouse vs lakehouse | Warehouse: easy, fast SQL, governed; vendor format and price | Lakehouse: open formats, any engine, ML friendly; more to operate |
| Star schema vs wide table | Star: one definition per dimension, less duplication | One big table: no joins, simple to query, harder to correct |
| SCD type 1 vs type 2 | Type 1: simple, rewrites history | Type 2: correct history, more rows and careful joins |
| Freshness | Batch: cheap, simple, hours old | Streaming: minutes old, small files, more operations |
| Partitions | Coarse (month): fewer files, more bytes per query | Fine (hour): precise pruning, small files |
| Compression | Snappy / LZ4: fast | Zstandard: smaller, a bit more CPU |

**When you need none of this:** with a few million rows, a read replica plus materialized views, or DuckDB over Parquet exports, answers most questions.

## 10. Anti-patterns

- **Reports on the primary database.**
- **A lake without owners, a catalog or quality checks:** a data swamp.
- **CSV or JSON as the long-term format:** no types, no statistics, large.
- **Over-partitioning** and never compacting.
- **Non-idempotent loads** (`INSERT` again after a failure).
- **Every team defining "revenue" on its own.** Define metrics once, in the gold layer.
- **Copying personal data everywhere "just in case".**
- **Using the warehouse as the backend of a customer-facing page** with thousands of requests per second. Serve results from a cache or a real-time OLAP store (ClickHouse, Druid, Pinot).

## 11. Design Checklist

- [ ] Questions, freshness and data volume known before choosing tools
- [ ] Analytics isolated from the OLTP database
- [ ] Raw data kept immutable, so everything can be rebuilt
- [ ] Grain stated for each fact table; SCD type chosen per attribute
- [ ] Parquet plus a table format; partitioned and sorted by common filters
- [ ] Compaction and snapshot expiry scheduled
- [ ] Loads idempotent; backfill procedure tested
- [ ] Data contracts, quality tests and lineage
- [ ] Column-level access, masking, retention and erasure
- [ ] Cost limits (bytes scanned, auto-suspend) and alerts on freshness

## 12. Code Examples

| Class | Scenario |
|---|---|
| [`ColumnarFile`](src/main/java/com/sysdesign/warehouse/ColumnarFile.java) | Row groups, min/max skipping, column projection |
| [`RunLengthColumn`](src/main/java/com/sysdesign/warehouse/RunLengthColumn.java) | Dictionary and run-length encoding |
| [`CustomerDimension`](src/main/java/com/sysdesign/warehouse/CustomerDimension.java) | SCD type 2 with as-of lookup |
| [`LakeTable`](src/main/java/com/sysdesign/warehouse/LakeTable.java) | Partition pruning, compaction, snapshots, optimistic commits |
| [`WarehouseDemo`](src/main/java/com/sysdesign/warehouse/WarehouseDemo.java) | Runs all five scenarios |

### Run it

From `14-search-and-storage/`:

```bash
mvn test -pl data-warehouse-and-lake
java -cp data-warehouse-and-lake/target/classes com.sysdesign.warehouse.WarehouseDemo
```

### The same with Apache Iceberg (Spark SQL)

Illustrative snippets, not run in this module.

```sql
CREATE TABLE lake.sales (sold_at TIMESTAMP, customer_id STRING, region STRING, cents BIGINT)
USING iceberg
PARTITIONED BY (days(sold_at));          -- hidden partitioning: just filter on sold_at

-- idempotent load
MERGE INTO lake.orders t USING staged_orders s ON t.order_id = s.order_id
WHEN MATCHED THEN UPDATE SET *
WHEN NOT MATCHED THEN INSERT *;

-- time travel
SELECT count(*) FROM lake.sales TIMESTAMP AS OF '2026-12-01 00:00:00';

-- maintenance
CALL lake.system.rewrite_data_files(table => 'sales');
CALL lake.system.expire_snapshots(table => 'sales', older_than => TIMESTAMP '2026-11-24 00:00:00');

-- fact joined to the dimension row that was valid at the time
SELECT c.region, sum(f.cents)
FROM fact_sales f JOIN dim_customer c ON f.customer_key = c.customer_key
GROUP BY c.region;
```

From Java, Spring Batch is a common choice for extracts, Debezium for CDC, and Flink or Spark for transformations.

---

## 13. Interview Questions

1. **OLTP vs OLAP?**
   OLTP: many short transactions on a few current rows, row storage. OLAP: few large aggregations over history, column storage.

2. **Why are columnar formats faster for analytics?**
   They read only the needed columns, compress similar values well, and skip row groups using min/max statistics.

3. **Warehouse, lake or lakehouse?**
   Warehouse: modelled, structured data with fast SQL. Lake: cheap files of any type, schema on read. Lakehouse: lake files plus a table format that adds ACID commits, schema evolution and time travel.

4. **What do Iceberg and Delta add to Parquet files?**
   Metadata that says which files belong to the table: atomic commits, snapshot isolation, safe schema and partition evolution, statistics for planning, row-level deletes.

5. **What is a star schema?**
   A fact table at a fixed grain, with foreign keys to descriptive dimension tables. Few joins, easy to understand and fast to query.

6. **Explain SCD type 2.**
   Each change to a tracked attribute adds a row with a new surrogate key and a validity interval. Facts reference the key valid when they happened, so history stays correct.

7. **How do you get data from the services into the warehouse?**
   CDC or outbox events through Kafka into a raw layer, then ELT into cleaned and modelled layers. Avoid nightly dumps from the primary and direct coupling to internal tables.

8. **What is the small-file problem?**
   Frequent small writes create many files, so planning and opening files takes longer than reading data. Write larger batches and compact regularly.

9. **How do you handle a GDPR erasure request in a lake?**
   Delete the rows by key, rewrite the affected files, expire old snapshots so the files are physically removed, and cover the raw layer and backups. Alternatively, encrypt per person and destroy the key.

10. **A nightly job failed halfway. How do you make re-running it safe?**
    Idempotent loads: overwrite the affected partition or merge on a business key, and publish the result with one atomic commit.

---

## 14. References

- Ralph Kimball, Margy Ross, *The Data Warehouse Toolkit*, 3rd ed. (Wiley)
- Martin Kleppmann, *Designing Data-Intensive Applications*, chapter 3: column-oriented storage (O'Reilly)
- Michael Armbrust et al., *Lakehouse: A New Generation of Open Platforms that Unify Data Warehousing and Advanced Analytics* (CIDR 2021)
- Joe Reis, Matt Housley, *Fundamentals of Data Engineering* (O'Reilly)
- Apache Iceberg table specification; Apache Parquet format documentation

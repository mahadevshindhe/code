# Module 14 – Search and Storage

Where data goes when the main database is the wrong tool: full-text search over an inverted index (Elasticsearch), large files in an object store (blob storage), and analytics over history (data warehouse and data lake). Each topic has detailed notes with diagrams (`README.md`) and runnable Java 21 examples with JUnit 5 tests.

All three topics use only the JDK and run small in-memory models of the real systems: a sharded search index with segments and BM25, an S3-style versioned bucket with multipart uploads and presigned URLs, and a columnar file plus an Iceberg-style table. Each README also shows the production equivalent (Elasticsearch Java client, AWS SDK v2, Spark/Iceberg SQL).

| # | Topic | What you'll be able to do | Demo class |
|---|---|---|---|
| 1 | [Blob Storage](blob-storage) | Move files off your servers with presigned URLs; design keys, multipart uploads, versioning and lifecycle rules | `com.sysdesign.blob.BlobDemo` |
| 2 | [Elasticsearch](elasticsearch) | Explain relevance, near-real-time search, sharding and paging; keep an index in sync with the database | `com.sysdesign.search.SearchDemo` |
| 3 | [Data Warehouse and Lake](data-warehouse-and-lake) | Separate OLTP from OLAP; model facts and dimensions; use columnar files, partitions and table formats | `com.sysdesign.warehouse.WarehouseDemo` |

**Suggested order:** 1 → 2 → 3. Object storage comes first because search snapshots and the data lake both sit on top of it.

## How the pieces fit together

The transactional database stays the **system of record**. Search and analytics are **derived copies**: they lag slightly, and you must be able to rebuild them.

```mermaid
flowchart LR
    client([Client])
    app[Java service]
    db[(PostgreSQL<br/>system of record)]
    log[[Kafka<br/>change events]]
    es[(Elasticsearch<br/>search copy)]
    blob[(Object store<br/>files)]
    lake[(Lake tables<br/>Parquet + Iceberg)]
    bi([BI / ML])

    client -->|API calls| app
    client -->|presigned upload / download| blob
    app -->|rows + object keys| db
    app -->|search queries| es
    db -->|outbox / CDC| log
    log --> es
    log --> lake
    lake --> bi
```

## Choosing a store

```mermaid
flowchart TD
    q1{What do you need?}
    q1 -->|Fetch or update rows by key,<br/>with transactions| oltp[Relational / NoSQL database]
    q1 -->|Ranked free-text search,<br/>typos, facets| q2{Small corpus and<br/>simple relevance?}
    q2 -->|yes| pg[Database full-text index]
    q2 -->|no| es[Elasticsearch / OpenSearch]
    q1 -->|Store files: images,<br/>video, backups| blob[Object store + metadata row]
    q1 -->|Aggregate months of history| q3{Mostly SQL reports on<br/>structured data?}
    q3 -->|yes| dwh[Data warehouse]
    q3 -->|no, also raw files,<br/>ML, many engines| lake[Lakehouse]
```

## Build and run

Requires JDK 21+ and Maven 3.9+. From this folder:

```bash
mvn test                                   # build all three topics and run every test
mvn test -pl elasticsearch                 # one topic only
java -cp elasticsearch/target/classes com.sysdesign.search.SearchDemo
```

Swap in any topic and demo class from the table above.

## Layout

```
14-search-and-storage/
├── pom.xml                         # parent: Java 21, JUnit 5
└── <topic>/
    ├── README.md                   # notes: concept, diagrams, scenarios, trade-offs, interview Q&A
    ├── pom.xml
    └── src/
        ├── main/java/com/sysdesign/<package>/   # model + a *Demo runner
        └── test/java/com/sysdesign/<package>/   # JUnit tests for the scenarios
```

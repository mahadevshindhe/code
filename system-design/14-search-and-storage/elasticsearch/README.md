# Elasticsearch

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

Elasticsearch is a **distributed search engine** built on Apache Lucene. Its core is the **inverted index**: instead of storing "document → words", it stores "word → documents". Finding every document that contains a word is then a lookup, not a scan.

```mermaid
flowchart LR
    subgraph docs[Documents]
        d1["1: Trail running shoes"]
        d2["2: Running watch"]
        d3["3: Trail map"]
    end
    an["Analyzer<br/>tokenize, lowercase,<br/>stop words, stem"]
    subgraph inv[Inverted index: term → postings]
        t1["map → 3"]
        t2["running → 1, 2"]
        t3["shoe → 1"]
        t4["trail → 1, 3"]
        t5["watch → 2"]
    end
    d1 --> an
    d2 --> an
    d3 --> an
    an --> inv
```

| Concept | What it means |
|---|---|
| **Document / index** | A JSON document; an index is a collection of them with a **mapping** (the schema). |
| **Analyzer** | Turns text into terms. It runs on documents *and* on queries, so both sides must use compatible chains. |
| **`text` vs `keyword`** | `text` is analyzed, for full-text search. `keyword` is one exact value, for filters, sorting and aggregations. |
| **Shard** | A slice of the index; each one is a complete Lucene index. The primary shard count is fixed when the index is created. |
| **Replica** | A copy of a shard on another node: survives node loss and serves reads. |
| **Segment** | An immutable file inside a shard. New documents create new segments; background merges combine them. |
| **Refresh** | Makes recent writes searchable. Every 1 s by default, hence "near real time". |
| **Translog** | A per-shard write-ahead log. It makes writes durable before segments are flushed to disk. |
| **BM25** | The default relevance score: rare terms count more, repeated terms help less and less, long documents are penalised. |

## 2. Why It Matters for an Architect

- **`LIKE '%term%'` does not scale.** A normal B-tree index cannot serve a leading wildcard, so the database scans the table, and it has no notion of "best match".
- **It is a derived copy, never the system of record.** There are no multi-document transactions and the copy lags. You must be able to rebuild the index from the database.
- **Keeping it in sync is the hard part.** Writing to the database and to Elasticsearch from the same method is a dual write that eventually diverges. Use an outbox or CDC (section 9).
- **Shard count is a long-term decision.** Changing it means shrink, split or reindex.
- **It is a cluster to operate:** heap, disk watermarks, shard balance, version upgrades. For a small corpus, PostgreSQL full-text search (`tsvector` + GIN) is often enough.

## 3. Scenario: Analysis

[`Analyzer`](src/main/java/com/sysdesign/search/Analyzer.java): `"The Running Shoes, for Trails!"` becomes `[running, shoe, trail]`, so the query `running shoe trail` matches it. Most "why doesn't my search find this?" bugs are analyzer mismatches; in a real cluster, check with the `_analyze` API.

Changing the analyzer changes the terms on disk, so existing documents must be **reindexed**. Always query through an **alias** so that the switch has no downtime:

```mermaid
flowchart LR
    app[Application] --> alias{{"alias: products"}}
    alias -->|"1. before"| v1[(products_v1<br/>old mapping)]
    alias -.->|"3. atomic swap"| v2[(products_v2<br/>new mapping)]
    v1 -->|"2. _reindex, plus changes<br/>made meanwhile"| v2
```

## 4. Scenario: Relevance with BM25

[`Shard`](src/main/java/com/sysdesign/search/Shard.java) scores each document by summing, over the query terms:

```
score(term, doc) = idf(term) × tf / (tf + k1 × (1 − b + b × docLength / avgDocLength))
idf(term)        = ln(1 + (N − df + 0.5) / (df + 0.5))        k1 = 1.2, b = 0.75
```

For the query `trail running shoe` on six products:

| Product | Score | Why |
|---|---|---|
| `Trail running shoes` | 1.045 | Matches all three terms |
| `Trail map` | 0.568 | One match, but on the rarest term, in a very short text |
| `Leather office shoes` | 0.335 | One fairly common term |
| `Road running shoes with extra cushioning for long marathon…` | 0.314 | **Two** matches, but a long text |
| `Running watch`, `Running socks` | 0.244 | One match on the most common term |

The fourth row shows why pure BM25 is only a starting point. In practice you add field boosts (`title^3`), `minimum_should_match`, and signals such as popularity or recency (`function_score`). To match on meaning rather than words, combine BM25 with vector search (`dense_vector` + kNN) and fuse both rankings, for example with reciprocal rank fusion.

## 5. Scenario: Filters and Facets

The query `running` returns the hits plus counts per category: `{clothing=1, electronics=1, footwear=2}`. Those counts drive the filter sidebar of a shop. In Elasticsearch, facets are **aggregations** on `keyword` or numeric fields.

Use **filter context** for yes/no conditions (`category`, `inStock`, price range): filters compute no score and can be cached. Use **query context** only for what should affect the ranking.

## 6. Scenario: Near Real Time

A write goes to an in-memory buffer and the translog. It becomes searchable only when a refresh turns the buffer into a segment: the demo finds 0 hits before the refresh and 1 after.

```mermaid
sequenceDiagram
    participant C as Client
    participant P as Primary shard
    participant T as Translog
    participant R as Replica shard
    C->>P: index document
    P->>P: add to in-memory buffer
    P->>T: append and fsync
    P->>R: replicate
    R-->>P: ok
    P-->>C: 201 Created (durable, not yet searchable)
    Note over P,R: refresh, every 1 s by default
    P->>P: buffer becomes a searchable segment
    C->>P: search
    P-->>C: document found
```

- "Read your own write" after saving: get the document **by id** (real time by default), or index with `refresh=wait_for`.
- Do not force `refresh=true` on every write: it creates many tiny segments.
- During bulk loads, raise `refresh_interval` (for example to `30s`, or `-1` to disable it) and restore it afterwards.

## 7. Scenario: Updates and Merges

Segments are immutable, so an update marks the old copy as deleted and writes a new one. Five updates of one document leave 5 segments and 5 stored documents; a merge brings that back to 1.

```mermaid
flowchart LR
    s1["segment 1<br/>p1 v1 ✗"]
    s2["segment 2<br/>p1 v2 ✗, p2"]
    s3["segment 3<br/>p1 v3"]
    m(["background merge"])
    big["new segment<br/>p2, p1 v3"]
    s1 --> m
    s2 --> m
    s3 --> m
    m --> big
```

Consequence: frequently changing fields (view counters, stock levels) are expensive, because every change rewrites the whole document. Batch them or keep them elsewhere. For logs, delete whole time-based indices (data streams + ILM) instead of individual documents.

## 8. Scenario: Scatter-Gather and Deep Pagination

[`SearchIndex`](src/main/java/com/sysdesign/search/SearchIndex.java): a document lives on `hash(id) % shards`, but a search must ask **every** shard, because each one may hold good matches.

```mermaid
flowchart TB
    c([Client]) --> co[Coordinating node]
    co -->|"1. query: your best from + size?"| s0[Shard 0]
    co -->|1. query| s1[Shard 1]
    co -->|1. query| s2[Shard 2]
    s0 -.->|"2. ids + scores"| co
    s1 -.->|2. ids + scores| co
    s2 -.->|2. ids + scores| co
    co -->|"3. merge, sort, fetch the page's documents"| c
```

With 5 shards and a page size of 10:

| Request | Hits the coordinator sorts |
|---|---|
| `from=0` | 50 |
| `from=9990` | 50,000 |
| `search_after=<last hit>` | 50 |

This is why Elasticsearch rejects `from + size` above 10,000 (`index.max_result_window`). Use **`search_after`** with a unique tiebreaker in the sort, plus a **point in time (PIT)** if the pages must come from one consistent view.

The response is as slow as the slowest shard, so more shards also mean worse tail latency.

## 9. Keeping the Index in Sync

```mermaid
flowchart LR
    app[Service] -->|"one transaction:<br/>row + outbox event"| db[(PostgreSQL)]
    db -->|Debezium / relay| k[[Kafka topic<br/>key = productId]]
    k --> ix["Indexer<br/>bulk API, idempotent"]
    ix --> es[(Elasticsearch)]
    ix -.->|failed documents| dlq[[Dead-letter topic]]
    db -.->|full rebuild when needed| ix
```

- **Id:** use the business id as `_id`, so a redelivered event overwrites instead of duplicating.
- **Order:** use external versioning (`version_type=external` with the row version), so that a late event cannot overwrite newer data.
- **Bulk responses:** a `_bulk` call can return HTTP 200 while single items failed. Always check `errors`.
- **Monitoring:** measure the lag from database commit to searchable, and compare counts regularly.

See [Transactional Outbox](../../06-messaging-and-streaming/transactional-outbox).

## 10. Sizing

| Input | Rule of thumb |
|---|---|
| Shard size | 10–50 GB each |
| Primary shards | total index size ÷ target shard size |
| Replicas | at least 1 for availability; more for read throughput |
| JVM heap | at most 50 % of RAM, and below about 31 GB so that compressed pointers stay on; the rest is file system cache |

Example: 300 GB of index data ÷ 30 GB = 10 primaries. With 1 replica that is 20 shards and 600 GB of disk, plus headroom for merges and the disk watermarks. Treat this as a starting point and benchmark with your own data (Rally).

## 11. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Search engine vs database full-text | Elasticsearch: relevance, facets, scale; a second system to run and sync | PostgreSQL: transactional, nothing new to operate; weaker relevance tuning |
| Shard count | Few large: less overhead, slower recovery | Many small: more parallelism, more fan-out and cluster metadata |
| Refresh interval | 1 s: fresh results, more segments | 30 s+: higher indexing throughput, stale results |
| Data model | Denormalised documents: fast queries, updates touch many documents | `nested` / parent-child: fewer rewrites, slower queries |
| Paging | `from`/`size`: jump to any page, limited depth | `search_after`: constant cost, next page only |
| Ranking | BM25: cheap, explainable | Hybrid with vectors: finds synonyms and intent; needs embeddings, memory and tuning |

## 12. Anti-patterns

- **Elasticsearch as the primary database.**
- **Dual writes** from the service to the database and the index.
- **Dynamic mapping in production:** arbitrary JSON keys lead to a mapping explosion and wrongly guessed types. Use explicit mappings.
- **Sorting or aggregating on `text` fields:** use a `keyword` sub-field.
- **Leading wildcards** (`*phone`): they scan the term dictionary. Use n-grams or the `wildcard` field type.
- **One index per customer** with thousands of customers: too many shards. Use a shared index with a filter and routing.
- **An open cluster on the internet.** Keep security enabled, keep it on a private network, and never let browsers query it directly.

## 13. Design Checklist

- [ ] Database full-text search considered first
- [ ] Explicit mapping; `text` and `keyword` chosen per field
- [ ] Reads and writes go through aliases; reindexing rehearsed
- [ ] Sync through outbox/CDC, idempotent, with a dead-letter path
- [ ] Shard count calculated from data size; at least 1 replica
- [ ] Deep paging uses `search_after`
- [ ] Relevance tested against a set of real queries with expected results
- [ ] Alerts on indexing lag, p99 latency, heap, disk, rejected requests and cluster status
- [ ] Behaviour defined for when search is down (for example, category browsing from the database)

## 14. Code Examples

| Class | Scenario |
|---|---|
| [`Analyzer`](src/main/java/com/sysdesign/search/Analyzer.java) | Tokenizing, stop words, simple stemming |
| [`Segment`](src/main/java/com/sysdesign/search/Segment.java) | Immutable inverted index with delete markers |
| [`Shard`](src/main/java/com/sysdesign/search/Shard.java) | Buffer, refresh, merge, BM25, filter, facets |
| [`SearchIndex`](src/main/java/com/sysdesign/search/SearchIndex.java) | Hash routing, scatter-gather, offset and cursor paging |
| [`SearchDemo`](src/main/java/com/sysdesign/search/SearchDemo.java) | Runs all six scenarios |

### Run it

From `14-search-and-storage/`:

```bash
mvn test -pl elasticsearch
java -cp elasticsearch/target/classes com.sysdesign.search.SearchDemo
```

### The same with Elasticsearch

Illustrative snippets, not compiled in this module.

```
PUT /products_v1
{
  "settings": { "number_of_shards": 3, "number_of_replicas": 1 },
  "mappings": {
    "dynamic": "strict",
    "properties": {
      "name":     { "type": "text", "analyzer": "english" },
      "category": { "type": "keyword" },
      "price":    { "type": "scaled_float", "scaling_factor": 100 }
    }
  },
  "aliases": { "products": {} }
}
```

```java
// Elasticsearch Java API client
SearchResponse<Product> response = client.search(s -> s
        .index("products")
        .query(q -> q.bool(b -> b
                .must(m -> m.match(t -> t.field("name").query("trail running shoe").fuzziness("AUTO")))
                .filter(f -> f.term(t -> t.field("category").value("footwear")))))
        .aggregations("categories", a -> a.terms(t -> t.field("category")))
        .size(10), Product.class);

// Spring Data Elasticsearch
interface ProductRepository extends ElasticsearchRepository<Product, String> {
    Page<Product> findByNameAndCategory(String name, String category, Pageable pageable);
}
```

For integration tests use Testcontainers' `ElasticsearchContainer`.

---

## 15. Interview Questions

1. **What is an inverted index?**
   A map from each term to the documents that contain it (with frequencies and positions). A query looks up its terms and combines the lists instead of scanning documents.

2. **Why is Elasticsearch only "near" real time?**
   Writes are searchable after a refresh turns the in-memory buffer into a segment, by default every second. Fetching by id is real time.

3. **How do you keep the index consistent with the database?**
   No dual writes. Publish changes through an outbox or CDC, index idempotently with the business id and external versions, monitor the lag, and be able to rebuild from the database.

4. **Why can't you simply change the number of primary shards?**
   Documents are routed by `hash(id) % shards`; a different count would look for documents in the wrong place. Use the split/shrink APIs or reindex into a new index behind an alias.

5. **What is wrong with `from=100000&size=10`?**
   Every shard must return its top 100,010 hits and the coordinator sorts them all to keep 10. Use `search_after` with a PIT.

6. **`text` or `keyword`?**
   `text` for searching inside language; `keyword` for exact filters, sorting and aggregations. Many fields have both (`name` and `name.keyword`).

7. **How do you change a mapping without downtime?**
   Create a new index, reindex into it, replay changes made meanwhile, verify, then swap the alias atomically. Keep the old index for rollback.

8. **How would you build autocomplete?**
   `search_as_you_type` or edge n-grams when suggestions must respect filters; the completion suggester (an in-memory FST) for the fastest pure prefix lookup. Debounce in the client.

9. **What happens when a node dies?**
   Replicas of its primaries on other nodes are promoted, and the cluster is yellow until new replicas are built. A shard with no surviving copy makes the cluster red and that data unavailable.

10. **When would you not use it?**
    Lookups by key, transactional data, or a small corpus where the database's full-text index is good enough.

---

## 16. References

- Elastic documentation: *Near real-time search*, *Size your shards*, *Paginate search results*, *Similarity settings*
- Clinton Gormley, Zachary Tong, *Elasticsearch: The Definitive Guide* (O'Reilly; old version, still good on concepts)
- Doug Turnbull, John Berryman, *Relevant Search* (Manning)
- Stephen Robertson, Hugo Zaragoza, *The Probabilistic Relevance Framework: BM25 and Beyond* (2009)
- Spring Data Elasticsearch reference documentation

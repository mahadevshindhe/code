# 04 — Vector stores (Day 4)

## Concepts
- **Exact vs approximate (ANN)** search. Indexes: **HNSW** (default, fast, memory-heavy), IVF, PQ/scalar quantization (memory ↓, recall ↓).
- **Metadata filtering**: pre-filter vs post-filter — matters for ACLs and multi-tenancy.
- **Hybrid support**: some stores do dense + sparse (BM25/SPLADE) natively (Qdrant, Weaviate, OpenSearch, Milvus).

## Selection guide
| Situation | Pick |
|---|---|
| Already on Postgres, < ~10M vectors | **pgvector** (one less system to run) |
| Dedicated vector workload, filters, hybrid | **Qdrant** / Weaviate |
| Billions of vectors, GPU | **Milvus** |
| Already on Elastic/OpenSearch | Use its kNN + BM25 |
| Prototype | Chroma |

## Architect takeaways
- Estimate memory: `vectors × dims × 4 bytes × ~1.5` (HNSW overhead). 10M × 768 ≈ 46 GB raw.
- Re-embedding the whole corpus is required when you change embedding model — plan for it (versioned collections).

## HNSW knobs you will be asked about
| Parameter | Effect | Typical |
|---|---|---|
| `m` | Links per node. ↑ = better recall, more RAM | 16 (32 for high-dim / high recall) |
| `ef_construction` | Build-time search width. ↑ = better graph, slower build | 64–200 |
| `ef` / `ef_search` | Query-time search width. ↑ = better recall, higher latency | 40–128, tune against recall@k |

## Lab
Load the same chunks into Qdrant and pgvector (`docker compose up -d qdrant pgvector` from `00-setup/lab`). Compare filter queries and latency.

| File | What it shows |
|---|---|
| [`lab/qdrant_vs_pgvector.py`](lab/qdrant_vs_pgvector.py) | Embeds once, loads identical vectors into both stores, runs unfiltered and **ACL-filtered** search (`groups` metadata from `data/acl.json`), prints p50 latency and top-1 source |
| [`lab/capacity_estimate.py`](lab/capacity_estimate.py) | RAM estimate for N vectors × D dims at float32 / float16 / int8 / binary quantization |

```
python 04-vector-stores/lab/qdrant_vs_pgvector.py
python 04-vector-stores/lab/capacity_estimate.py 10_000_000 768
```
Re-running `qdrant_vs_pgvector.py` appends duplicate points; drop the `compare` collection/table first for clean numbers.

### ACL filtering — the pattern
```python
from llama_index.core.vector_stores import MetadataFilters, MetadataFilter, FilterOperator
acl = MetadataFilters(filters=[MetadataFilter(key="groups", value=user.groups, operator=FilterOperator.IN)])
retriever = index.as_retriever(similarity_top_k=5, filters=acl)   # pre-filter inside the store
```
Operator semantics for list-valued fields differ by store (Qdrant `IN` = match-any; pgvector `ANY` = `jsonb ?|`). Test your filter against the real store with a user who must see **nothing**.

### Raw SQL view (pgvector)
```sql
CREATE EXTENSION IF NOT EXISTS vector;
CREATE TABLE chunks (id bigserial PRIMARY KEY, content text, groups text[], embedding vector(768));
CREATE INDEX ON chunks USING hnsw (embedding vector_cosine_ops) WITH (m = 16, ef_construction = 64);
CREATE INDEX ON chunks USING gin (groups);

SET hnsw.ef_search = 40;
SELECT id, content, 1 - (embedding <=> $1) AS cosine
FROM chunks
WHERE groups && ARRAY['all-staff']          -- ACL filter, same query, same transaction
ORDER BY embedding <=> $1
LIMIT 5;
```
Watch out: with a selective `WHERE`, HNSW may return fewer than `LIMIT` rows (filtering happens after the graph walk). pgvector ≥ 0.8 has `hnsw.iterative_scan = relaxed_order` for this.

### Raw Qdrant view
```python
from qdrant_client.models import Filter, FieldCondition, MatchAny
client.query_points("docs", query=qvec, limit=5,
    query_filter=Filter(must=[FieldCondition(key="groups", match=MatchAny(any=["all-staff"]))]))
client.create_payload_index("docs", field_name="groups", field_schema="keyword")  # make filters fast
```

## Go deeper
- Pinecone "Vector Database" & "HNSW" articles; Qdrant docs on quantization; ann-benchmarks.com.

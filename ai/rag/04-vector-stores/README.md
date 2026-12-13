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

## Lab
Load the same chunks into Qdrant and pgvector (`docker run pgvector/pgvector:pg16`). Compare filter queries and latency.

## Go deeper
- Pinecone "Vector Database" & "HNSW" articles; Qdrant docs on quantization; ann-benchmarks.com.

# 05 — Advanced retrieval (Day 5)

## Concepts (in order of ROI)
1. **Hybrid search** — dense + BM25, fused with Reciprocal Rank Fusion (RRF). Fixes exact-term misses.
2. **Reranking** — retrieve 20–50 with a cheap retriever, rerank with a cross-encoder (bge-reranker), keep top 3–5. Biggest single quality win.
3. **Query transformation** — rewrite, multi-query, HyDE (embed a hypothetical answer), step-back, decomposition for multi-hop.
4. **Small-to-big / sentence window** — match on small chunks, send the parent section to the LLM.
5. **Metadata/self-query routing** — extract filters (date, product) from the question.
6. **Context compression** — trim irrelevant sentences to save tokens.

## Architect takeaways
- Each step adds **latency and cost**; add them only when evaluation (module 06) shows a gap.
- Typical production pipeline: query rewrite → hybrid retrieve (k=30) → rerank (k=5) → generate with citations.

## Lab
Add to your module 02 pipeline: (a) BM25 + vector with RRF, (b) bge-reranker. Re-run your question list.

| File | What it shows |
|---|---|
| [`lab/hybrid_rerank.py`](lab/hybrid_rerank.py) | Three pipelines on the same questions: naive vector, hybrid (BM25 + vector, RRF), hybrid k=20 → cross-encoder rerank to 3. Includes a 6-line `rrf()` with a self-check |
| [`lab/query_transforms.py`](lab/query_transforms.py) | Baseline vs HyDE vs multi-query (LLM rewrites + RRF) vs sentence-window (small-to-big) on a vague, conversational question |

```
python 05-advanced-retrieval/lab/hybrid_rerank.py            # retrieval only, fast
python 05-advanced-retrieval/lab/hybrid_rerank.py --answer   # + generated answers
python 05-advanced-retrieval/lab/query_transforms.py all
```

### Reciprocal Rank Fusion in one function
```python
def rrf(rankings, k=60):
    scores = {}
    for ranking in rankings:
        for rank, doc in enumerate(ranking, start=1):
            scores[doc] = scores.get(doc, 0) + 1 / (k + rank)
    return sorted(scores, key=scores.get, reverse=True)
```
It uses ranks, not scores — BM25 scores (0–20+) and cosine (0–1) never have to be normalised. `k=60` damps the effect of the very top ranks.

### The production pipeline in LlamaIndex
```python
vector = index.as_retriever(similarity_top_k=20)
bm25   = BM25Retriever.from_defaults(nodes=nodes, similarity_top_k=20)
hybrid = QueryFusionRetriever([vector, bm25], mode="reciprocal_rerank",
                              similarity_top_k=20, num_queries=1)        # num_queries>1 adds LLM rewrites
engine = RetrieverQueryEngine.from_args(
    hybrid, node_postprocessors=[SentenceTransformerRerank(model="BAAI/bge-reranker-v2-m3", top_n=5)])
```
`BM25Retriever` here is in-memory over the node list — fine for labs. In production use the store's native sparse index
(Qdrant: `QdrantVectorStore(..., enable_hybrid=True, fastembed_sparse_model="Qdrant/bm25")`; OpenSearch/Elastic: BM25 + kNN in one query).

### Bi-encoder vs cross-encoder
| | Bi-encoder (embedding) | Cross-encoder (reranker) |
|---|---|---|
| Input | query and doc encoded **separately** | query + doc encoded **together** |
| Precompute docs? | Yes → millions searchable in ms | No → every pair scored at query time |
| Accuracy | Good | Better (sees word-level interactions) |
| Use for | First-stage recall (k=20–50) | Second-stage precision (→ k=3–5) |

### Which technique fixes which failure
| Symptom (from your module 02 notes) | Try |
|---|---|
| Misses exact IDs, codes, names | Hybrid (BM25) |
| Right doc in top-20 but not top-3 | Reranker |
| Vague / conversational questions | Multi-query, HyDE, query rewrite |
| Chunk matched, but answer lacks surrounding detail | Sentence-window / parent-child |
| Question names a product/date the store can filter on | Self-query metadata filter |
| Prompt too long / slow / costly | Rerank to fewer chunks, context compression |

## Go deeper
- LlamaIndex "Advanced Retrieval" guides; Sentence-Transformers cross-encoder docs; ColBERT paper.

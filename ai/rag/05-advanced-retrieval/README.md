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

## Go deeper
- LlamaIndex "Advanced Retrieval" guides; Sentence-Transformers cross-encoder docs; ColBERT paper.

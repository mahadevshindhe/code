# 09 — Capstone

## Fast-track deliverable (Day 10): RAG design doc (≤ 2 pages)
1. Use case, users, success metrics
2. Data sources, volume, update frequency, access control
3. Architecture diagram (ingestion + query paths)
4. Key decisions with alternatives (embedding model, vector store, chunking, LLM, hosting)
5. Evaluation plan (golden set, metrics, thresholds)
6. Risks: hallucination, injection, data leakage, cost, latency — and mitigations
7. Rollout plan: pilot → feedback → scale

## Deep-track deliverable: working system
- Ingestion job with incremental updates + ACL metadata
- Hybrid retrieval + rerank + citations
- Ragas eval in CI with a pass threshold
- Langfuse tracing
- (Java option) Spring AI REST service in front of it

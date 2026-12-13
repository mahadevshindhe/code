# 08 — Production architecture (Days 8–9)

## Reference architecture
```
            ┌────────────── Offline / ingestion ──────────────┐
 Sources ─▶ │ connectors → queue → parse → chunk → embed → upsert │ ─▶ Vector store / search index
 (S3, SP,   │  (change detection, ACL capture, versioning)        │    + doc store + (graph)
  Confluence)└─────────────────────────────────────────────────┘
                                                                        ▲
            ┌──────────────── Online / query ─────────────────┐         │
 User ─▶ API gateway ─▶ RAG service: authZ → guardrails(in) → query rewrite → retrieve (ACL filter) ─┘
                         → rerank → prompt build → LLM gateway → guardrails(out) → answer + citations
                         ↳ semantic cache   ↳ tracing (Langfuse/OTel)   ↳ feedback store → eval
```

## Checklist
**Security**
- Document-level ACLs enforced at retrieval (filter by user's groups) — never rely on the LLM to hide data.
- Prompt injection from retrieved content (indirect injection); output filtering; PII redaction at ingest.
- OWASP Top 10 for LLM Apps.

**Quality** — golden set in CI, online feedback, "I don't know" behaviour, citations mandatory.

**Latency** — budget: retrieve < 200 ms, rerank < 300 ms, LLM first token < 1 s; stream responses; semantic cache.

**Cost** — tokens in × out per query, embedding cost at (re)index, GPU vs API. Smaller model + better retrieval often beats bigger model.

**Operations** — index freshness SLA, re-embedding migrations (blue/green collections), model version pinning, tracing every step.

**Multi-tenancy** — collection-per-tenant vs shared collection + tenant filter.

## Architect takeaways
- The LLM is a replaceable component behind an **LLM gateway** (LiteLLM). Keep the retrieval layer model-agnostic.
- Write ADRs for: embedding model, vector store, chunking, LLM hosting (self-host vs API), eval strategy.

## Lab
Draw this for your own org's use case. Add Langfuse (`docker compose` from langfuse repo) to your pipeline and view a trace.

## Go deeper
- Spring AI reference docs (ETL pipeline, Advisors, VectorStore); LiteLLM; Langfuse; NVIDIA/AWS/Azure RAG reference architectures.

# RAG Learning Track — Solution Architect Fast Track

Goal: be able to **design, defend, and review** a production RAG system in ~2 weeks,
using only open-source tools that run on a laptop. Then go deep module by module.

## The open-source stack (all free, all local)

| Layer | Default pick | Alternatives worth knowing |
|---|---|---|
| LLM runtime | **Ollama** (`llama3.2`, `qwen2.5:7b`) | vLLM, llama.cpp, LM Studio |
| Embeddings | **nomic-embed-text** / **bge-m3** (via Ollama) | sentence-transformers, e5, gte |
| Vector store | **Qdrant** (Docker) | pgvector, Chroma, Milvus, Weaviate, OpenSearch |
| Orchestration | **LlamaIndex** (Python) | LangChain/LangGraph, Haystack, **Spring AI** (Java) |
| Parsing | **Docling** | Unstructured, PyMuPDF, Apache Tika |
| Reranker | **bge-reranker-v2-m3** | cross-encoders, ColBERT |
| Evaluation | **Ragas** | DeepEval, TruLens, promptfoo |
| Observability | **Langfuse** (self-host) | Arize Phoenix, OpenTelemetry |
| Graph RAG | **Neo4j** + LightRAG | Microsoft GraphRAG |
| Chat UI | Open WebUI | Streamlit, Gradio |

## Folder structure

```
rag/
├── README.md                        ← you are here: plan + schedule
├── 00-setup/                        Ollama, Qdrant, Python env (½ day)
├── 01-foundations/                  LLMs, tokens, embeddings, similarity, RAG vs fine-tune
├── 02-naive-rag/                    first end-to-end pipeline in ~50 lines
├── 03-ingestion-chunking/           parsing, chunking strategies, metadata
├── 04-vector-stores/                ANN indexes, filtering, store selection
├── 05-advanced-retrieval/           hybrid search, reranking, query transforms
├── 06-evaluation/                   golden sets, Ragas metrics, regression gates
├── 07-graph-and-agentic-rag/        GraphRAG, agentic RAG, tools/MCP
├── 08-production-architecture/      reference architecture, security, cost, ops
└── 09-capstone/                     design doc + working system
```

Each module folder has a `README.md` with: **concepts → architect takeaways → lab → done when → go deeper**.
Put your own code in `<module>/lab/` and notes in `<module>/notes.md`.

## Track 1 — Fast track for Solution Architects (10 days × ~2 h)

Focus: concepts, trade-offs, and one working pipeline. Skim the "go deeper" sections.

| Day | Module | Outcome |
|---|---|---|
| 1 | 00-setup + 01-foundations | Local LLM + embeddings running; can explain embeddings & cosine similarity |
| 2 | 02-naive-rag | Working Q&A over your own PDFs |
| 3 | 03-ingestion-chunking | Know the 4 chunking strategies and when each fails |
| 4 | 04-vector-stores | Can pick a vector DB and justify it (HNSW, filters, scale) |
| 5 | 05-advanced-retrieval | Hybrid + rerank added; measurable quality jump |
| 6 | 06-evaluation | 20-question golden set; Ragas scores before/after |
| 7 | 07-graph-and-agentic-rag | Know when GraphRAG / agents are worth the cost |
| 8–9 | 08-production-architecture | Reference architecture + security/cost/latency checklist |
| 10 | 09-capstone (design doc only) | A 2-page RAG design doc you could present to a review board |

**Exit criteria for Track 1:** you can whiteboard a RAG system, name the failure modes
(bad chunking, missed retrieval, hallucination, prompt injection, stale index, ACL leaks),
and say which component fixes each.

## Track 2 — Depth (4–6 weeks, pick per interest)

1. **Retrieval engineering** — chunking experiments, embedding model benchmarks (MTEB), fine-tuning embeddings, ColBERT/late interaction, SPLADE.
2. **Evaluation & quality** — synthetic test generation, LLM-as-judge calibration, CI regression gates, online feedback loops.
3. **Graph & agentic** — LightRAG/GraphRAG on Neo4j, LangGraph agents, MCP tool servers, multi-hop QA.
4. **Production** — Spring AI service, Kubernetes deploy, Langfuse tracing, semantic caching, multi-tenancy, document-level ACLs, incremental re-indexing.
5. **Multimodal** — tables, images, ColPali-style visual retrieval.

## Core reading (free)

- Lewis et al., 2020 — *Retrieval-Augmented Generation for Knowledge-Intensive NLP* (the original paper)
- Gao et al., 2023 — *Retrieval-Augmented Generation for LLMs: A Survey* (best map of the field)
- LlamaIndex docs → "Understanding RAG" + "Optimizing" sections
- Pinecone Learning Center (vendor, but the concept articles are neutral and excellent)
- Ragas docs → metrics explanations
- OWASP Top 10 for LLM Applications (security)
- Microsoft GraphRAG paper — *From Local to Global* (Edge et al., 2024)

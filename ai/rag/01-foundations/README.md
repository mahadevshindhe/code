# 01 — Foundations (Day 1)

## Concepts
- **LLM basics**: tokens, context window, temperature, why LLMs hallucinate (no grounding, stale knowledge).
- **Embeddings**: text → dense vector; similar meaning ≈ nearby vectors. Dimensions (384–1024), cosine vs dot product.
- **Semantic vs lexical search**: embeddings catch paraphrase; BM25 catches exact terms (IDs, codes, names).
- **What RAG is**: retrieve relevant context at query time, put it in the prompt, generate a grounded answer with citations.
- **RAG vs fine-tuning vs long context**:
  | Need | Use |
  |---|---|
  | Fresh / private / changing facts, citations | RAG |
  | Style, format, domain jargon, behaviour | Fine-tuning |
  | Small, fixed corpus (< ~100 pages) | Long context (just stuff it in) |

## Architect takeaways
- RAG is a **search problem first**, an LLM problem second. Most failures are retrieval failures.
- The two pipelines: **offline indexing** (ingest → chunk → embed → store) and **online query** (embed query → retrieve → augment → generate).

## Lab
Embed 5 sentences with `nomic-embed-text`, print the cosine similarity matrix. Note which pairs score high and why.

## Done when
You can explain to a non-ML stakeholder why RAG beats fine-tuning for "chat with our policy docs".

## Go deeper
- 3Blue1Brown — "But what is a GPT?" (video)
- Jay Alammar — "The Illustrated Word2vec"
- MTEB leaderboard (Hugging Face) — how embedding models are compared

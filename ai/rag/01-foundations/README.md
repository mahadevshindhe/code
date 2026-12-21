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

## Key formulas
- **Cosine similarity**: `cos(a, b) = (a · b) / (‖a‖ ‖b‖)` → 1 = same direction, 0 = unrelated. If vectors are normalised, cosine = dot product (that's why many stores let you choose either).
- **Tokens**: ≈ 4 English characters or ¾ of a word. Cost and context limits are counted in tokens, not characters.
- **Temperature**: 0 = deterministic, pick the most likely token; use 0–0.2 for RAG answers.

## Lab
| File | What it shows |
|---|---|
| [`lab/similarity.py`](lab/similarity.py) | Embeds 5 sentences, prints the cosine matrix, and compares semantic (cosine) vs lexical (word overlap) on a paraphrase pair and an exact-ID pair |
| [`lab/grounding_demo.py`](lab/grounding_demo.py) | Same question to `llama3.2` without context (hallucinates/refuses) and with a handbook section pasted in (grounded) — RAG in one prompt |

```
python 01-foundations/lab/similarity.py
python 01-foundations/lab/grounding_demo.py
```
Record in `notes.md`: which pairs scored high and why; what the model said without context.

Core idea in 6 lines:
```python
import numpy as np, ollama
vecs = np.array(ollama.embed(model="nomic-embed-text", input=sentences)["embeddings"])
unit = vecs / np.linalg.norm(vecs, axis=1, keepdims=True)
similarity = unit @ unit.T          # (n × n) cosine matrix
best = similarity[0].argsort()[::-1][1:]   # most similar sentences to sentence 0
```

## Done when
You can explain to a non-ML stakeholder why RAG beats fine-tuning for "chat with our policy docs".

## Go deeper
- 3Blue1Brown — "But what is a GPT?" (video)
- Jay Alammar — "The Illustrated Word2vec"
- MTEB leaderboard (Hugging Face) — how embedding models are compared

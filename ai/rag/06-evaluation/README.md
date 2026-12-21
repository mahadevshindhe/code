# 06 — Evaluation (Day 6)

## Concepts
- **Golden dataset**: 20–100 real questions + expected answers + expected source docs. Your most valuable asset.
- **Retrieval metrics**: hit rate / recall@k, MRR, context precision, context recall.
- **Generation metrics**: faithfulness (grounded in context?), answer relevancy, answer correctness.
- **LLM-as-judge**: cheap and scalable, but spot-check against humans.
- **Online signals**: thumbs up/down, citation clicks, "no answer" rate.

## Architect takeaways
- No eval = no engineering. Every change (chunk size, model, reranker) must move a metric.
- Separate **retrieval** from **generation** failures — they have different fixes.
- Put eval in CI as a regression gate.

## Metric cheat-sheet
| Metric | Question it answers | Needs | Low score → fix |
|---|---|---|---|
| Hit rate@k | Is the right doc in the top-k at all? | expected source | chunking, embeddings, hybrid |
| MRR | Is it ranked near the top? | expected source | reranker |
| Context precision | Are retrieved chunks relevant (and ranked first)? | reference | reranker, smaller k |
| Context recall | Do chunks contain everything the answer needs? | reference | larger k, chunk size, query rewrite |
| Faithfulness | Is every claim in the answer supported by the context? | contexts | prompt ("only from context"), smaller/better context, stronger LLM |
| Answer relevancy | Does it answer the question asked? | question | prompt, LLM |

Read them as a 2×2: **retrieval good / bad × generation good / bad**. Fix retrieval first — a perfect LLM cannot answer from the wrong chunks.

## Lab
Write 20 Q&A pairs for your corpus. Run Ragas (`faithfulness`, `answer_relevancy`, `context_precision`, `context_recall`)
using Ollama as the judge. Compare naive (module 02) vs hybrid+rerank (module 05).

| File | What it shows |
|---|---|
| [`lab/golden_set.jsonl`](lab/golden_set.jsonl) | 15 questions over `data/sample`, tagged by type: fact, exact-id, paraphrase, reasoning, multi-hop, **unanswerable**. Extend to 20+ |
| [`lab/retrieval_metrics.py`](lab/retrieval_metrics.py) | Hit rate@k and MRR, no LLM needed — seconds per run. Lists the questions that missed top-1 |
| [`lab/run_ragas.py`](lab/run_ragas.py) | Runs a pipeline (`naive` or `hybrid-rerank`) over the golden set, scores with Ragas using an Ollama judge, writes CSV, exits 1 below thresholds |
| [`lab/eval-ci.yml`](lab/eval-ci.yml) | GitHub Actions job that runs both as a merge gate on a self-hosted Ollama runner |

```
python 06-evaluation/lab/retrieval_metrics.py --k 5
python 06-evaluation/lab/run_ragas.py --pipeline naive
python 06-evaluation/lab/run_ragas.py --pipeline hybrid-rerank --judge qwen2.5:7b
```
Record both score tables in `notes.md` — that before/after table is the evidence for module 05's added cost.

### Golden set format
```json
{"id": "q09", "question": "Who leads the team that owns the Billing Service?",
 "reference": "Priya Raman, head of the Platform team.", "source": "handbook.md", "type": "multi-hop"}
```
Tag by `type` so you can slice scores: a pipeline can average 0.85 while scoring 0.2 on multi-hop.
Include **unanswerable** questions — they are the only way to measure hallucination on out-of-scope queries.

### Building a golden set fast
1. Pull 50 real questions from support tickets / search logs / Slack (better than invented ones).
2. Have an SME write the reference answer and the source doc for each.
3. Bootstrap more with Ragas `TestsetGenerator` (synthetic Q&A from your docs) — then **review every one**.
4. Version it in git next to the code; it changes only by PR.

## Go deeper
- Ragas docs; DeepEval; "Judging LLM-as-a-Judge" (Zheng et al., 2023); Langfuse/Phoenix eval tracing.

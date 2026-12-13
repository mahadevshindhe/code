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

## Lab
Write 20 Q&A pairs for your corpus. Run Ragas (`faithfulness`, `answer_relevancy`, `context_precision`, `context_recall`)
using Ollama as the judge. Compare naive (module 02) vs hybrid+rerank (module 05).

## Go deeper
- Ragas docs; DeepEval; "Judging LLM-as-a-Judge" (Zheng et al., 2023); Langfuse/Phoenix eval tracing.

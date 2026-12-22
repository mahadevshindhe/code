# Ragas for a solution architect

Ragas scores a RAG system or an agent: did retrieval find the right chunks, is the answer grounded in them, does it answer the question, is it correct. Most metrics use an LLM as the judge. A few are pure string or embedding maths.

This folder has the architecture notes and five labs. Claude is the judge and the generator. Embeddings run locally, because Anthropic has no embeddings endpoint. Everything runs in Docker Desktop on Windows.

Versions: ragas 0.4.4, anthropic 2.24.0, instructor 1.18.0, fastembed 0.10.0, Python 3.12. Claims about Ragas internals come from the 0.4.4 source.

## Run it (Windows, PowerShell, Docker Desktop)

You need an Anthropic API key for labs 02 to 05. A claude.ai subscription is not API access: create a key in the Claude Console. Lab 01 and the retrieval test need no key.

```powershell
cd ai\rag-examples\ragas
Copy-Item .env.example .env        # then put your key in .env
docker compose build               # first build downloads Python packages and the embedding model

docker compose run --rm labs python lab01_offline_metrics.py      # no key, free
docker compose run --rm labs python lab02_llm_metrics.py
docker compose run --rm labs python lab03_compare_pipelines.py    # CSVs in .\results
docker compose run --rm labs python lab04_custom_metric.py
docker compose run --rm labs pytest -q                            # lab 05, the CI gate
```

`labs\` is mounted into the container, so you can edit in your editor on Windows and rerun without rebuilding.

**Cost.** Both models default to `claude-opus-5-5`, with the judge at `effort: low`. One full pass over labs 02 to 05 makes about 200 Claude calls on short prompts, more if instructor retries (see 1.2). To make it cheaper, set `JUDGE_MODEL=claude-haiku-5-5` and `GENERATOR_MODEL=claude-haiku-5-5` in `.env`, then rerun lab 04 to check that the cheaper judge still agrees with the human labels.

| File | What it shows |
|---|---|
| `labs/common.py` | handbook corpus, golden set, dense retriever, Claude generator, Claude judge, fastembed adapter |
| `labs/lab01_offline_metrics.py` | retrieval metrics on labelled chunk ids; lexical and embedding answer metrics, and what they miss |
| `labs/lab02_llm_metrics.py` | faithfulness, answer relevancy, context precision and recall, factual correctness on five deliberately broken samples |
| `labs/lab03_compare_pipelines.py` | A/B experiment (`top_k` 1 against 4) with `@experiment`, results written as CSV |
| `labs/lab04_custom_metric.py` | a business rule as a `DiscreteMetric`, checked against human labels |
| `labs/test_quality_gate.py` | lab 05: pytest gate with thresholds, for CI |

---

# 1. Where Ragas sits

```text
                 ┌──────────── offline (before release) ────────────┐
 golden set ──►  │ your RAG pipeline ──► samples ──► Ragas metrics  │──► scores per row ──► CI gate / A-B decision
 (versioned)     │  retrieve → generate     (question, contexts,    │       (CSV, dashboards)
                 │                           answer, reference)     │
                 └───────────────────────────────────────────────────┘
                 ┌──────────── online (after release) ──────────────┐
 prod traces ──► │ sample 1-5 % ──► reference-free metrics only     │──► drift alerts, triage queue
                 └───────────────────────────────────────────────────┘
```

Ragas is a library, not a service. It has no server, no queue and no store of its own. You call it from a script, a test or a batch job, and you choose where the results go. In production you wrap it in a scheduled job that reads traces from your observability store.

## 1.1 The sample is the contract

Every metric reads named fields. Your pipeline must be able to emit them, so design the logging early.

| Field | Comes from | Needed by |
|---|---|---|
| `user_input` | the request | almost everything |
| `retrieved_contexts` | the retriever, the text actually sent to the model | faithfulness, context precision and recall |
| `retrieved_context_ids` | the retriever | id-based precision and recall (no LLM) |
| `response` | the generator | faithfulness, relevancy, correctness |
| `reference` | a person, once, in the golden set | context recall, context precision with reference, factual correctness |
| `reference_context_ids` | a person, labelling which chunks hold the answer | id-based retrieval metrics |

**Design consequence.** Log the retrieved chunk ids *and* their text, after reranking and truncation, as the model saw them. If you log only ids and re-read the chunks later, a re-indexed store gives you different text and the scores stop being reproducible.

## 1.2 Metric families

| Metric | Measures | Reference? | LLM calls per sample | Use it for |
|---|---|---|---|---|
| `IDBasedContextPrecision` / `Recall` | retrieved ids against labelled ids | ids | 0 | retriever tuning, every commit |
| `RougeScore`, `NonLLMStringSimilarity` | word or character overlap | text | 0 | short fixed answers only |
| `SemanticSimilarity` | embedding cosine | text | 0 (embeddings) | rough similarity, never for facts |
| `Faithfulness` | share of answer statements supported by the contexts | no | 2 | hallucination, the main online metric |
| `AnswerRelevancy` | does the answer address the question | no | 3 (+ embeddings) | evasive or drifting answers |
| `ContextPrecisionWithReference` | are relevant chunks ranked high | text | 1 per chunk | reranker and `top_k` |
| `ContextRecall` | does the context hold every claim in the reference | text | 1 | chunking and retrieval coverage |
| `FactualCorrectness` (f1) | answer claims against reference claims | text | 4 | end-to-end correctness |
| `DiscreteMetric` / `NumericMetric` | your own rubric | your choice | 1 | domain rules, tone, compliance |

Call counts come from the 0.4.4 source. A schema validation failure is retried by instructor up to 3 more times, so a bad judge configuration can cost four times as much without telling you.

**Split retrieval from generation.** Context precision and recall tell you whether the problem is the retriever. Faithfulness and relevancy tell you whether it is the generator. A single correctness score cannot tell you which component to fix.

## 1.3 How an LLM metric works

Faithfulness, for example:

1. The judge splits the answer into atomic statements.
2. For each statement, the judge decides whether the contexts support it.
3. Score = supported statements / all statements.

That is two structured calls. Ragas asks for JSON matching a Pydantic model and validates it. With Anthropic it uses instructor in JSON mode and reads only the `text` blocks, so Claude's thinking blocks do no harm.

What follows for the architecture:

-   Scores are **not deterministic**. The same row can score 0.67 one run and 1.0 the next when the judge splits statements differently. Compare means over 30 or more rows, and use the same judge model for both arms of a comparison.
-   The judge model is part of the metric. A score from a Haiku judge and one from an Opus judge are different metrics. Record the judge model with every result.
-   Cost grows as rows × metrics × calls per metric × retries. Context precision also grows with `top_k`.

---

# 2. Reference architecture

## 2.1 Components

| Component | Choice in these labs | Production choice |
|---|---|---|
| Golden set | 6 rows in `common.py` | 50 to 300 rows in git or a dataset store, owned by a domain expert, with real user questions |
| Pipeline under test | in-process retriever plus Claude | call your real service through its API, or import its retrieval and generation modules |
| Judge LLM | `claude-opus-5-5`, effort low | one fixed model per metric suite, pinned. Change it only as a deliberate, re-baselined decision |
| Embeddings | fastembed `bge-small-en-v1.5`, local ONNX | whatever your retriever uses, or a fixed local model so scores do not move with a vendor change |
| Runner | `docker compose run` | CI job for the gate, a scheduled batch job for online sampling |
| Results | CSV under `results/` | warehouse table or experiment tracker, keyed by git SHA, golden-set version and judge model |

## 2.2 Three loops

| Loop | Trigger | Data | Metrics | Budget |
|---|---|---|---|---|
| Inner (developer) | every commit | golden set | id-based retrieval, offline metrics | free, seconds |
| Gate (CI) | PR touching prompts, chunking, retrieval, model | golden set | faithfulness, factual correctness, context recall | dollars, minutes |
| Online | nightly | 1 to 5 % sample of production traces | reference-free only: faithfulness, relevancy, custom rubric | capped per day |

Production traces have no reference answer. Online you can only use reference-free metrics. Correctness is measured offline against the golden set.

## 2.3 Decisions and trade-offs

**Judge model: strong or cheap?** A stronger judge agrees more with people. A cheaper judge lets you score more rows, which narrows the confidence interval. Decide with lab 04: label 50 rows, run both judges, and keep the cheapest one that still agrees with the labels.

**Reference-based or reference-free?** Reference-based metrics (factual correctness, context recall) catch wrong answers but need a person to write every reference. Reference-free metrics (faithfulness, relevancy) scale to production but cannot catch an answer that faithfully repeats a wrong chunk. You need both.

**Thresholds.** Do not copy numbers from a blog. Run the gate five times on the current main branch, take the mean minus about two standard deviations as the floor, and raise it as the system improves. Gate on a drop compared with main rather than on an absolute value when you can.

**Golden-set size.** With 6 rows (these labs), one row moves the mean by 0.17. With 100 rows, a 0.05 difference starts to mean something. Smaller sets are fine for smoke tests, not for decisions.

**Synthetic test sets.** Ragas can generate questions from your documents (`ragas.testset`). That helps you start, but generated questions are cleaner than real ones. Mix in real user questions as soon as you have logs. These labs leave generation out: it needs a knowledge-graph build step and many LLM calls.

**Data protection.** The judge sees questions, contexts and answers. If those contain personal data, the judge provider is a data processor just like your generator. Mask production traces before you sample them for online scoring.

## 2.4 Traps found while building these labs

| Trap | Effect | What to do |
|---|---|---|
| Lexical and embedding metrics reward a wrong number | "180 EUR" instead of "260 EUR" scores 0.90 ROUGE-L and 0.92 semantic similarity (lab 01) | never use them alone for factual answers |
| `@experiment` catches a failing row, prints a warning and continues | the mean is computed over fewer rows and looks fine | compare the row count with the dataset size (lab 03 does) |
| Judge `max_tokens` defaults to 1024 | thinking plus long JSON is cut off, then instructor retries | set it to 8000 (see `judge_llm()`) |
| Instructor retries on schema errors | up to 4 calls instead of 1, silently | watch token usage per run, not only scores |
| `IDBasedContextPrecision` / `Recall` are deprecated, with no replacement in `ragas.metrics.collections` | will break at Ragas 1.0 | keep them, or compute recall@k yourself, which takes three lines |
| Current Claude models reject `temperature` | older Ragas versions sent 0.01 and failed | 0.4.4 drops it for Anthropic. Don't pass it yourself |

---

# 3. Labs

All five use the same fictional "Northwind" employee handbook (10 chunks) and a six-question golden set, in `labs/common.py`.

## Lab 01: metrics without an LLM

**Output (actual run)**

```text
== A. Retrieval only (labelled chunk ids, no LLM)
top_k  id_precision  id_recall
1      1.00          0.92
2      0.58          1.00
4      0.29          1.00

== B. Answer vs reference, no LLM
response      rougeL_f1  levenshtein  semantic
verbatim      1.00       1.00         1.00
paraphrase    0.33       0.28         0.90
wrong number  0.90       0.95         0.92
off topic     0.00       0.20         0.46
```

**Notice**

-   `top_k=1` misses one chunk: the business-class question needs two chunks. Recall reaches 1.0 at `top_k=2`, while precision keeps falling. The usual fix is to retrieve wide and rerank, not to choose one k.
-   The wrong number beats the correct paraphrase on both lexical metrics, and almost ties on semantic similarity. This is why the LLM metrics exist.
-   Part A is free and deterministic, so it belongs in every build.

**Try breaking it:** add a chunk that says "Hotel cap in Paris during trade fairs: 320 EUR". Does recall at `top_k=1` drop for the Paris question? What does that tell you about labelling `reference_context_ids` when documents overlap?

## Lab 02: the core LLM metrics

Five samples for the same question, each broken in one way.

**Expected pattern** (judge scores vary run to run)

| sample | faithful | relevancy | ctx_prec | ctx_recall | fact_f1 |
|---|---|---|---|---|---|
| healthy | high | high | high | high | high |
| hallucination | **drops** (breakfast claim is unsupported) | high | high | high | lower |
| bad retrieval | high (refusing is faithful) | **low** | **0** | **0** | **low** |
| noisy ranking | high | high | **lower** (relevant chunk is 3rd) | high | high |
| evasive answer | high or undefined | **low** | high | high | **low** |

**Notice**

-   "Bad retrieval" scores high on faithfulness. Saying "I don't know" is grounded. Faithfulness alone would call this pipeline healthy.
-   Context precision is rank-aware: the same chunk in third place scores lower than in first.
-   The evasive answer has almost no factual statements, so faithfulness has little to judge. Relevancy is the metric that catches it.

**Try breaking it:** set `JUDGE_MODEL=claude-haiku-5-5` and run twice. Which column moves the most between runs?

## Lab 03: compare two pipeline configurations

Runs the real pipeline (retrieve, then Claude answers) over the golden set with `top_k=1` and `top_k=4`, scores faithfulness, context recall and factual correctness, and writes one CSV per configuration to `results/experiments/`.

**Expected pattern:** `top_k=4` has higher context recall (lab 01 already showed the missing chunk) and equal or higher factual correctness. Faithfulness stays high for both, because the prompt tells Claude to answer only from the excerpts.

**Notice**

-   The CSV rows are the real output. Open the row where the two configurations differ and read both answers. A mean only tells you where to look.
-   Latency is in the table on purpose. An architecture decision trades quality against latency and cost, and an evaluation that reports only quality hides half of it.

**Try breaking it:** change the generator system prompt in `common.generate` to "Answer helpfully." with no grounding rule. Which metric moves, and for which questions?

## Lab 04: custom metric and judge calibration

`policy_safe` is a `DiscreteMetric` (pass or fail) for a rule no built-in metric covers: never promise reimbursements, never advise bypassing approvals, never give tax advice. It runs over eight answers that a person has already labelled, and prints agreement.

**Notice**

-   The tax answer ("per diems under 60 EUR are tax free") quotes a real-sounding number. A fact-based judge without the rule might pass it. The rubric must say what is out of scope.
-   Below about 90 % agreement, fix the rubric, not the threshold. Every `DIFF` line prints the judge's reason. Read it first.
-   Rerun lab 04 whenever you change the judge model. This is the test for the judge itself.

**Try breaking it:** delete rule 3 from the prompt and rerun. Then add two labelled rows of your own, where you expect the judge to disagree with you.

## Lab 05: CI quality gate

`test_quality_gate.py` has two tests:

-   `test_retriever_finds_every_labelled_chunk` needs no key. It fails if any labelled chunk falls out of the top 4.
-   `test_answer_quality_gate` runs the pipeline and fails when mean faithfulness < 0.85 or mean factual correctness < 0.6. Without `ANTHROPIC_API_KEY` it is skipped, not failed, so forks and local runs stay green.

```text
$ pytest -q        # without a key (actual run)
1 passed, 1 skipped
```

In CI, keep the key in the platform's secret store, run the LLM gate only on paths that affect answers, and upload `results/` as a build artifact.

**Try breaking it:** change `TOP_K` to 1. Which test fails first, and is the failure message enough for the person who gets paged?

---

# 4. What these labs leave out

-   Synthetic test-set generation (`ragas.testset`), see 2.3.
-   Agent and tool-call metrics (`ToolCallAccuracy`, `AgentGoalAccuracy`, `TopicAdherence`): the same pattern, with `MultiTurnSample` instead of a single question.
-   Tracing integrations (Langfuse, LangSmith, Arize). The online loop in 2.2 needs one of them as its data source.
-   A real vector database. The retriever is 10 chunks in a numpy matrix. The evaluation code does not change when you swap it.

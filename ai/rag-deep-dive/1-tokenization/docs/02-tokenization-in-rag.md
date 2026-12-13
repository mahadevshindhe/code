# 02 — Where Tokenization Matters in a RAG Pipeline

```
 INGESTION                                              QUERY TIME
 ─────────                                              ──────────
 Documents                                              User query
    │                                                       │
    ▼                                                       ▼
 [A] Clean / normalize text                         [A'] Same normalization
    │                                                       │
    ▼                                                       │
 [B] CHUNKING (token-aware) ──┬──► [C] Embedding tokenizer  ├──► [C'] Embed query (same tokenizer!)
    │                         │        (max_seq_length)     │
    │                         └──► [D] Lexical tokenizer    ├──► [D'] BM25 query (same analyzer!)
    │                                  (BM25 / sparse)      │
    ▼                                                       ▼
 Vector DB + Keyword index ────────────────────────► Retrieve top-k ──► [E] Reranker (max length)
                                                                            │
                                                                            ▼
                                                     [F] Context packing in LLM token budget
                                                                            │
                                                                            ▼
                                                     [G] LLM generation (output tokens, cost)
```

Seven different tokenizers can touch the same text. Each stage is described below.

---

## [A] Normalization
- Unicode normalize (NFKC), fix whitespace, and remove boilerplate such as headers, footers and nav menus.
- Junk text wastes tokens in every later stage, and you pay for those tokens at ingestion **and** at query time.
- Apply the **same** normalization to the query.

## [B] Chunking — the most important tokenization decision
Chunk size must be measured in **tokens**, not characters:
- Character-based chunk sizes give very different token counts for code, tables or non-English text.
- The chunk must fit the embedding model (see [C]).

| Strategy | How | When |
|---|---|---|
| Fixed token window | N tokens, stride N−overlap | Baseline; uniform text |
| Recursive (token-measured) | Split on `\n\n` → `\n` → `. ` → ` ` until ≤ N tokens | **Default choice** for prose & docs |
| Sentence-aware | Pack whole sentences up to N tokens | QA over prose; avoids cut sentences |
| Structure-aware | Split on Markdown headers, HTML tags, code AST | Docs, code, legal |
| Semantic | Split where embedding similarity between sentences drops | Long heterogeneous docs |
| Parent–child / small-to-big | Embed small chunks, return the larger parent | Precision + context |
| Late chunking | Embed the whole doc with a long-context model, pool per chunk | Long-context embedders |

**Typical sizes:** 200–500 tokens with 10–20% overlap for QA. Smaller chunks give more precise matches.
Larger chunks give more context per hit. Tune on your own eval set.

**Overlap** stops a fact that spans a boundary from being lost, but it raises index size and can return duplicates.

## [C] Embedding-model tokenizer and truncation
Every embedding model has a **max sequence length**:

| Model | Tokenizer | Max tokens |
|---|---|---|
| `all-MiniLM-L6-v2` | WordPiece (uncased) | 256 (trained on 128) |
| `bge-base-en-v1.5`, `e5-base-v2` | WordPiece | 512 |
| `bge-m3` | SentencePiece (XLM-R) | 8192 |
| OpenAI `text-embedding-3-*` | `cl100k_base` BPE | 8191 |

⚠ **Silent truncation:** most libraries cut off tokens past the limit **without warning**, so the tail of
the chunk is never embedded and can't be retrieved. Count chunk tokens with the embedder's tokenizer.

Also: queries and documents must use the same tokenizer and model. Some models (E5, BGE) expect
prefixes like `"query: "` / `"passage: "`, and those prefixes also use tokens.

## [D] Lexical tokenization for keyword / hybrid search
BM25 and other sparse retrievers use **word-level** tokenization (an "analyzer"):
lowercase → split → remove stopwords → stem/lemmatize.

- `"Running"` and `"runs"` match only if you stem (`run`).
- Code identifiers (`getUserById`), error codes (`ERR-4031`) and SKUs break under naive analyzers. Use custom regexes.
- Index and query **must use the same analyzer**. A mismatch is a classic zero-results bug.
- Learned sparse models (SPLADE, BGE-M3 sparse) use the **subword** vocabulary as their term space.

Hybrid search (BM25 + dense) fixes most "exact term" failures of dense retrieval.

## [E] Reranker limits
Cross-encoder rerankers (`bge-reranker`, `ms-marco-MiniLM`) take `[CLS] query [SEP] chunk [SEP]` with a
limit of 512 tokens. **The query uses up part of the chunk's budget.** Long chunks get truncated during reranking.

## [F] Context-window budgeting
```
context_window = system_prompt + chat_history + retrieved_chunks + user_query + reserved_output
```
- Count the tokens of each part with the **generator LLM's** tokenizer, or with the provider's token-count API
  (for example Anthropic `client.messages.count_tokens(...)`).
- Pack chunks greedily by rank until the budget is used up. Never cut a chunk in the middle silently.
- "Lost in the middle": models attend best to the start and end of the context. Put the best chunks there.
- More context isn't always better. Irrelevant chunks hurt answer quality and add cost.

## [G] Cost and latency
Price = input tokens × input rate + output tokens × output rate. The same document uses a different
number of tokens in each tokenizer, so compare costs **with each provider's own tokenizer**.

➡ Hands-on: [notebook 03](../notebooks/03_token_aware_chunking.ipynb) (chunking) and
[notebook 04](../notebooks/04_tokenization_for_retrieval.ipynb) (BM25, truncation, budgeting).

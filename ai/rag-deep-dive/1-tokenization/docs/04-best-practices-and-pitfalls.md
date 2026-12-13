# 04 — Best Practices and Pitfalls

## Production checklist

- [ ] Chunk size is defined in **tokens of the embedding model's tokenizer**, not characters.
- [ ] Max chunk tokens + special tokens + any instruction prefix (`"passage: "`) ≤ embedder `max_seq_length`.
- [ ] Ingestion asserts or logs when a chunk would be truncated. Never let it happen silently.
- [ ] Chunk metadata stores `token_count`, `char_start`, `char_end` (for citations and budgeting).
- [ ] Query uses the **same normalization, tokenizer and prefixes** as the documents.
- [ ] BM25 index and query use the **same analyzer**, which keeps codes/IDs intact.
- [ ] Context packer counts tokens with the **generator's** tokenizer/API and reserves output tokens.
- [ ] Tokenizer versions are pinned. A model upgrade means re-checking chunk sizes and often re-indexing.
- [ ] Chunk size/overlap were tuned on a retrieval eval set (recall@k, MRR), not guessed.

## Common pitfalls

| Pitfall | Symptom | Fix |
|---|---|---|
| `len(text)` used as token count | Chunks 2–3× over limit on code / non-English text | Count with the real tokenizer |
| Silent embedder truncation | Facts at the end of chunks are never retrieved | Chunk ≤ max_len; validate at ingest |
| Using tiktoken to size chunks for a BERT embedder | Off-by-20–40% counts | Use the embedder's own tokenizer |
| Fixed-window splitting mid-sentence | Fragmented, low-quality embeddings | Recursive / sentence-aware splitting |
| Too much overlap | Duplicate hits fill top-k | 10–20% overlap; dedupe results |
| Uncased tokenizer for case-sensitive IDs | `"US"` ≈ `"us"`, `"SKU-A"` ≈ `"sku-a"` | Hybrid search with a case-preserving BM25 analyzer |
| Default analyzer splits `ERR-4031` into `err`, `4031` | Exact-code queries miss | Custom token pattern / keyword field |
| Tables & PDFs extracted as noise | Many tokens, little meaning | Better parsing (layout-aware), table → markdown |
| Counting only chunk tokens in the prompt | `context_length_exceeded` errors | Count system + history + chunks + query + output reserve |
| Chat-template overhead ignored | Off by a few tokens per message | Use the provider's count API or `apply_chat_template` |
| Detokenize(tokenize(x)) assumed == x | Corrupted text with WordPiece/[UNK] | Keep original text. Use offset mappings for spans |

## Sizing heuristics (starting points, then tune)

| Content | Chunk tokens | Overlap |
|---|---|---|
| FAQ / short answers | 100–200 | 0–20 |
| General docs / prose | 300–500 | 50–75 |
| Legal / technical specs | 500–800 (long-context embedder) | 75–100 |
| Source code | Per function/class (AST) | 0 |

## Debugging toolkit
- Print `tokenizer.convert_ids_to_tokens(ids)` to *see* how a problem query tokenizes.
- Use `return_offsets_mapping=True` (HF fast tokenizers) to map tokens back to character spans.
- Plot the token-count distribution of all chunks. Outliers point to parsing problems.
- Interactive visualizers: tiktokenizer.vercel.app, the HF tokenizer playground.

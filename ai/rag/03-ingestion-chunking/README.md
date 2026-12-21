# 03 — Ingestion & chunking (Day 3)

## Concepts
- **Parsing** is where quality is lost: tables, headers/footers, multi-column PDFs, scanned images (OCR).
  Use Docling or Unstructured for layout-aware parsing; output Markdown.
- **Chunking strategies**
  | Strategy | Good for | Fails when |
  |---|---|---|
  | Fixed size + overlap (e.g. 512 tok / 50) | Baseline, uniform text | Splits tables/sentences |
  | Recursive / structure-aware (headings) | Docs, wikis, Markdown | Very long sections |
  | Semantic (split on embedding shift) | Mixed-topic text | Costly at ingest |
  | Parent-child / small-to-big | Precise match + rich context | More storage, complexity |
- **Metadata**: source, page, section, date, owner, **ACL/tenant** — needed for filters, citations, security.
- **Incremental indexing**: hash documents, re-embed only changes, delete stale chunks.

## Architect takeaways
- Chunk size is a trade-off: small = precise retrieval, weak context; large = rich context, noisy retrieval.
- Design ingestion as a **pipeline/batch job** (queue, retries, idempotency), not a script.

## Lab
Index the same corpus with 3 chunkers (fixed 256, fixed 1024, markdown-heading). Ask the same 5 questions; record which wins.

| File | What it shows |
|---|---|
| [`lab/parse_with_docling.py`](lab/parse_with_docling.py) | PDF/DOCX → Markdown with Docling; tables and headings survive. Compare against `SimpleDirectoryReader`'s plain-text PDF output |
| [`lab/chunking_compare.py`](lab/chunking_compare.py) | Same corpus, 3 chunkers (+ semantic with `--semantic`), 5 questions; prints chunk count, avg size, top-1 hit, and the #1–#2 score gap |
| [`lab/incremental_ingest.py`](lab/incremental_ingest.py) | Ingestion as a pipeline: heading-then-size chunking, ACL + source metadata, contextual headers, hash-based incremental upsert **and delete** into Qdrant |

```
python 03-ingestion-chunking/lab/parse_with_docling.py my.pdf
python 03-ingestion-chunking/lab/chunking_compare.py --semantic
python 03-ingestion-chunking/lab/incremental_ingest.py    # run twice: 2nd run embeds 0 chunks
```

### Incremental indexing in LlamaIndex (the key lines)
```python
docs = SimpleDirectoryReader(path, filename_as_id=True).load_data()   # file path = stable doc id
pipeline = IngestionPipeline(
    transformations=[MarkdownNodeParser(), SentenceSplitter(chunk_size=512), embed_model],
    vector_store=qdrant_store,
    docstore=SimpleDocumentStore(),                       # remembers a hash per doc id
    docstore_strategy=DocstoreStrategy.UPSERTS_AND_DELETE,  # changed → re-embed, missing → delete
)
pipeline.run(documents=docs); pipeline.persist("pipeline_state")
```
In production swap `SimpleDocumentStore` for a Redis/Postgres docstore so state survives across workers.

### Metadata hygiene
Every metadata key is **embedded and sent to the LLM by default**. Exclude bookkeeping keys:
```python
doc.excluded_embed_metadata_keys += ["groups", "ingested_at", "file_path"]
doc.excluded_llm_metadata_keys   += ["groups", "ingested_at", "file_path"]
```

### What to look for in `chunking_compare.py` output
| Observation | Meaning |
|---|---|
| fixed-256 wins on narrow facts ("hotel limit") | Small chunks = precise match |
| fixed-1024 has small #1–#2 gaps | Large chunks mix topics → embeddings blur |
| markdown-heading keeps the support **table** whole | Structure-aware chunking protects tables |
| semantic takes far longer to build | It embeds every sentence at ingest |

## Go deeper
- Docling docs; LlamaIndex "Node Parsers"; Anthropic "Contextual Retrieval" blog post (prepend chunk context before embedding).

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

## Go deeper
- Docling docs; LlamaIndex "Node Parsers"; Anthropic "Contextual Retrieval" blog post (prepend chunk context before embedding).

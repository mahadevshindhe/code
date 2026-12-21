# data/ — shared corpus for all labs

Every lab reads from this folder (path is resolved relative to the script, so run labs from anywhere).

- `sample/` — a tiny fictional corpus (Acme Corp) written to exercise specific failure modes:
  - exact IDs (`EXP-4471`, `ACM-X200`) → vector search often misses these; BM25 finds them (module 05)
  - a 3-hop chain (Priya → Platform team → Billing Service → PostgreSQL) → GraphRAG (module 07)
  - `acl.json` maps each file to the groups allowed to read it (`products.md` is sales-only) → filtered retrieval (modules 04, 08)
  - a question with **no** answer in the corpus → hallucination check (module 02)
- Drop your own PDFs / DOCX / MD files into `own/` once the sample works. `own/` is the folder to point labs at for real experiments.

The golden Q&A set for this corpus lives in `../06-evaluation/lab/golden_set.jsonl`.

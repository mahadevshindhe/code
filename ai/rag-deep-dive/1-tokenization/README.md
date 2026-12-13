# RAG Deep Dive — Part 1: Tokenization

Tokenization is the first decision in a RAG pipeline that quietly controls everything after it:
how documents are **chunked**, whether chunks **fit the embedding model**, how **keyword search (BM25)** matches,
how much context fits in the **LLM prompt**, and what the system **costs**.

## Why Python (and not Java) for the examples

| Concern | Python | Java |
|---|---|---|
| Reference tokenizers (tiktoken, HF `tokenizers`, SentencePiece) | Native / official bindings | Ports or JNI wrappers (JTokkit, DJL) |
| RAG frameworks (LangChain, LlamaIndex, Haystack) | First-class | LangChain4j, Spring AI (fewer splitters) |
| Interactive learning | Jupyter notebooks | JShell (limited) |

Python is the right choice for *learning* tokenization. For production Java services, see
[docs/03-frameworks-and-tools.md](docs/03-frameworks-and-tools.md#java-ecosystem). It covers JTokkit, DJL and LangChain4j, which use the same concepts.

## Folder structure

```
1-tokenization/
├── README.md                         ← you are here (roadmap + setup)
├── requirements.txt                  ← Python dependencies for the notebooks
├── docs/
│   ├── 01-tokenization-fundamentals.md   ← what a token is; BPE, WordPiece, Unigram, byte-level
│   ├── 02-tokenization-in-rag.md         ← every place tokens matter in a RAG pipeline
│   ├── 03-frameworks-and-tools.md        ← tiktoken, HF, SentencePiece, NLTK/spaCy, LangChain, LlamaIndex, Java
│   └── 04-best-practices-and-pitfalls.md ← checklist + common production bugs
└── notebooks/
    ├── 01_tokenization_basics.ipynb       ← char/word/regex tokenizers + build BPE from scratch
    ├── 02_subword_tokenizers.ipynb        ← tiktoken vs WordPiece vs SentencePiece, side by side
    ├── 03_token_aware_chunking.ipynb      ← chunking by tokens, overlap, recursive & sentence-aware splitting
    └── 04_tokenization_for_retrieval.ipynb← BM25 tokenization, embedding truncation, context-window budgeting
```

## Learning path

1. Read `docs/01` → run `notebooks/01` (concepts, BPE by hand)
2. Read `docs/02` → run `notebooks/02` and `notebooks/03` (real tokenizers, chunking)
3. Run `notebooks/04` (retrieval + prompt budgeting)
4. Read `docs/03` and `docs/04` before building a production pipeline

## Setup

```bash
cd 1-tokenization
python -m venv .venv
# Windows:  .venv\Scripts\activate      macOS/Linux:  source .venv/bin/activate
pip install -r requirements.txt
jupyter notebook notebooks/
```

Notebook 01 uses only the standard library. Notebooks 02–04 download small tokenizer files
(a few MB, no model weights) from the Hugging Face Hub on first run, so they need internet once.

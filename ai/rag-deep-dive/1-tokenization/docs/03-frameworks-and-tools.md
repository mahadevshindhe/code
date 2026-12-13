# 03 — Frameworks and Tools

## Subword tokenizers (model-level)

| Tool | Algorithms | Strength | Snippet |
|---|---|---|---|
| **tiktoken** (OpenAI) | Byte-level BPE (`cl100k_base`, `o200k_base`) | Very fast. Exact counts for OpenAI models | `tiktoken.get_encoding("cl100k_base").encode(text)` |
| **HF `transformers` AutoTokenizer** | Any model on the Hub | The *exact* tokenizer of your embedder/reranker | `AutoTokenizer.from_pretrained("BAAI/bge-base-en-v1.5")` |
| **HF `tokenizers`** | BPE, WordPiece, Unigram (Rust) | Train custom tokenizers; offsets mapping | `Tokenizer(models.BPE())` + `BpeTrainer` |
| **SentencePiece** (Google) | BPE, Unigram | Language-agnostic, lossless | `spm.SentencePieceProcessor(model_file=...)` |
| **Provider token-count APIs** | Server-side | Exact counts for closed models (Claude, Gemini) | `anthropic.Anthropic().messages.count_tokens(model=..., messages=[...])` |

> Claude's tokenizer is not published as a local library. Use the Messages **count_tokens** endpoint for exact
> counts. For rough budgeting offline, `cl100k_base` is a reasonable *approximation*. Add a safety margin.

## Lexical / linguistic tokenizers (BM25, preprocessing)

| Tool | Use in RAG |
|---|---|
| **NLTK** | `word_tokenize`, `sent_tokenize` (Punkt), Porter/Snowball stemmers, stopword lists |
| **spaCy** | Fast, accurate sentence segmentation and lemmatization; language models for 20+ languages |
| **Elasticsearch / OpenSearch analyzers** | Production BM25: `standard`, `english`, custom char filters + token filters |
| **Lucene** (Java) | `StandardAnalyzer`, `EnglishAnalyzer`. The engine behind ES/Solr |
| **rank_bm25** | Minimal in-memory BM25 for prototyping |

## RAG framework splitters

### LangChain (`langchain-text-splitters`)
| Splitter | Token-aware? |
|---|---|
| `RecursiveCharacterTextSplitter.from_tiktoken_encoder(...)` | ✅ measures with tiktoken |
| `RecursiveCharacterTextSplitter.from_huggingface_tokenizer(tok, ...)` | ✅ measures with your embedder's tokenizer |
| `TokenTextSplitter` | ✅ fixed token windows (may cut mid-word/sentence) |
| `SentenceTransformersTokenTextSplitter` | ✅ sized to the ST model's limit |
| `MarkdownHeaderTextSplitter`, `HTMLHeaderTextSplitter` | Structure-aware (combine with a token splitter) |
| `RecursiveCharacterTextSplitter.from_language(Language.PYTHON, ...)` | Code-aware separators |
| `SemanticChunker` (langchain_experimental) | Embedding-similarity breakpoints |

### LlamaIndex
- `SentenceSplitter(chunk_size=512, chunk_overlap=50)`: token-measured, sentence-preserving (the default).
- `TokenTextSplitter`, `SemanticSplitterNodeParser`, `MarkdownNodeParser`, `CodeSplitter` (tree-sitter).
- `Settings.tokenizer = AutoTokenizer.from_pretrained(...).encode` makes all counts use your model's tokenizer.

### Haystack
- `DocumentSplitter(split_by="word" | "sentence" | "passage" | "token")`, `RecursiveDocumentSplitter`.

### Specialized chunkers
- **Chonkie**: lightweight token/sentence/semantic/late chunkers.
- **Unstructured.io**: `chunk_by_title`, element-aware chunking of PDFs/HTML.
- **semchunk**: fast recursive semantic chunking with any token counter.

## Java ecosystem

| Library | What it gives you |
|---|---|
| **JTokkit** (`com.knuddels:jtokkit`) | Pure-Java port of tiktoken (`cl100k_base`, `o200k_base`) |
| **DJL HuggingFace Tokenizers** (`ai.djl.huggingface:tokenizers`) | JNI binding to HF Rust tokenizers. Loads any `tokenizer.json` |
| **LangChain4j** | `DocumentSplitters.recursive(maxTokens, overlap, tokenizer)`, `OpenAiTokenizer` / `HuggingFaceTokenizer` |
| **Spring AI** | `TokenTextSplitter` (JTokkit-based) in the ETL pipeline |
| **Apache Lucene** | Analyzers for BM25 |
| **ONNX Runtime + DJL** | Run embedding models in-JVM with matching tokenizers |

```java
// JTokkit — count tokens in Java
EncodingRegistry registry = Encodings.newDefaultEncodingRegistry();
Encoding enc = registry.getEncoding(EncodingType.CL100K_BASE);
int count = enc.countTokens("Tokenization matters in RAG");

// DJL — use the exact tokenizer of your embedding model
HuggingFaceTokenizer tok = HuggingFaceTokenizer.newInstance("BAAI/bge-base-en-v1.5");
Encoding e = tok.encode("Tokenization matters in RAG");
long[] ids = e.getIds();

// LangChain4j — token-aware recursive chunking
DocumentSplitter splitter = DocumentSplitters.recursive(400, 50, new OpenAiTokenizer());
```

## Choosing a tool

| Question | Use |
|---|---|
| How many tokens will my **embedder** see? | That model's HF `AutoTokenizer` (or DJL in Java) |
| How many tokens will my **LLM** see / bill? | tiktoken for OpenAI; `count_tokens` API for Claude; HF tokenizer for open models |
| How should I **chunk**? | LangChain/LlamaIndex recursive or sentence splitter, *measured with the embedder's tokenizer* |
| **Keyword search** tokenization? | ES/OpenSearch/Lucene analyzer (prod) or NLTK + rank_bm25 (prototype) |
| Domain-specific vocabulary (code, chemistry)? | Train with HF `tokenizers` (only if you also train/fine-tune the model) |

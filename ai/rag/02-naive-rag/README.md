# 02 — Naive RAG end to end (Day 2)

## Concepts
Load → split → embed → index → retrieve top-k → prompt template → generate → cite sources.

```
            OFFLINE (indexing)                              ONLINE (query)
 files ─▶ load ─▶ chunk ─▶ embed ─▶ upsert ─▶ [Qdrant] ◀─ search ◀─ embed query ◀─ question
                                                  │
                                                  └─▶ top-k chunks ─▶ prompt(context + question) ─▶ LLM ─▶ answer + [n] citations
```

## Lab files
| File | What it shows |
|---|---|
| [`lab/rag_from_scratch.py`](lab/rag_from_scratch.py) | The whole pipeline with only `ollama` + `qdrant-client` — every step is a named function (chunk, embed, index, retrieve, answer). Read this first. |
| [`lab/naive_rag.py`](lab/naive_rag.py) | The same with LlamaIndex: reuses the collection between runs, `--reindex`, `--top-k`, `--data` flags, prints sources with scores |

```
python 02-naive-rag/lab/rag_from_scratch.py "What is the meal allowance when travelling?"
python 02-naive-rag/lab/naive_rag.py --reindex
python 02-naive-rag/lab/naive_rag.py --top-k 8 "What is form EXP-4471 used for?"
```
Both read the shared corpus in [`../data/sample`](../data/sample); point `--data` at `data/own` for your PDFs.

### The prompt is part of the design
```text
Answer ONLY from the numbered context below. Cite sources as [n].
If the context does not contain the answer, reply exactly: I don't know.
```
The "I don't know" escape hatch and mandatory citations are the cheapest hallucination controls you have.

### Core LlamaIndex version
The essence of `naive_rag.py`:
```python
from llama_index.core import SimpleDirectoryReader, VectorStoreIndex, StorageContext, Settings
from llama_index.llms.ollama import Ollama
from llama_index.embeddings.ollama import OllamaEmbedding
from llama_index.vector_stores.qdrant import QdrantVectorStore
import qdrant_client

Settings.llm = Ollama(model="llama3.2", request_timeout=120)
Settings.embed_model = OllamaEmbedding(model_name="nomic-embed-text")

store = QdrantVectorStore(client=qdrant_client.QdrantClient("localhost", port=6333), collection_name="docs")
index = VectorStoreIndex.from_documents(
    SimpleDirectoryReader("data/sample").load_data(),
    storage_context=StorageContext.from_defaults(vector_store=store),
)
resp = index.as_query_engine(similarity_top_k=4).query("What is ...?")
print(resp)
for n in resp.source_nodes:
    print(n.score, n.metadata.get("file_name"))
```

## Experiments (write results in notes.md)
- Ask a question whose answer is NOT in the docs. Does it hallucinate?
- Change `similarity_top_k` 2 → 8. Quality? Latency?
- Ask using an exact product code / ID. Does vector search find it?

| Try | Expected observation |
|---|---|
| "What is Acme's stock price?" | Not in corpus → should say "I don't know"; a 3B model often invents one |
| "What is form EXP-4471 used for?" | ID query — check whether the expense chunk is ranked #1 |
| "Who leads the team that owns the Billing Service?" | Needs two facts from different sentences — multi-hop (module 07) |
| `--top-k 2` vs `--top-k 8` | More context = higher recall, more noise, slower first token |

## Done when
You have a working pipeline and a list of 3+ failures you observed — those motivate modules 03–06.

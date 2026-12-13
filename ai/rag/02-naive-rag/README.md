# 02 — Naive RAG end to end (Day 2)

## Concepts
Load → split → embed → index → retrieve top-k → prompt template → generate → cite sources.

## Lab (LlamaIndex + Ollama + Qdrant)
Put a few PDFs in `lab/data/`, then:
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
    SimpleDirectoryReader("lab/data").load_data(),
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

## Done when
You have a working pipeline and a list of 3+ failures you observed — those motivate modules 03–06.

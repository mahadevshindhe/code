"""Naive RAG with LlamaIndex + Ollama + Qdrant.

Usage:
  python naive_rag.py --reindex                          # (re)build the 'docs' collection
  python naive_rag.py "How many days of leave do I get?"
  python naive_rag.py --top-k 8 "What is form EXP-4471?"
Corpus: ../../data/sample (override with --data).
"""
import argparse
from pathlib import Path

import qdrant_client
from llama_index.core import Settings, SimpleDirectoryReader, StorageContext, VectorStoreIndex
from llama_index.core.node_parser import SentenceSplitter
from llama_index.embeddings.ollama import OllamaEmbedding
from llama_index.llms.ollama import Ollama
from llama_index.vector_stores.qdrant import QdrantVectorStore

DEFAULT_DATA = Path(__file__).resolve().parents[2] / "data" / "sample"
COLLECTION = "docs"

Settings.llm = Ollama(model="llama3.2", request_timeout=120, temperature=0)
Settings.embed_model = OllamaEmbedding(model_name="nomic-embed-text")
Settings.node_parser = SentenceSplitter(chunk_size=512, chunk_overlap=50)


def get_index(data_dir: Path, reindex: bool) -> VectorStoreIndex:
    client = qdrant_client.QdrantClient("localhost", port=6333)
    if reindex and client.collection_exists(COLLECTION):
        client.delete_collection(COLLECTION)  # naive: full rebuild. Module 03 does incremental.
    store = QdrantVectorStore(client=client, collection_name=COLLECTION)

    if client.collection_exists(COLLECTION):
        return VectorStoreIndex.from_vector_store(store)  # reuse existing vectors, no re-embedding

    docs = SimpleDirectoryReader(str(data_dir), recursive=True).load_data()
    print(f"Indexing {len(docs)} documents from {data_dir} ...")
    return VectorStoreIndex.from_documents(docs, storage_context=StorageContext.from_defaults(vector_store=store))


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("question", nargs="?", default="How many days of paid annual leave do employees get?")
    p.add_argument("--data", type=Path, default=DEFAULT_DATA)
    p.add_argument("--top-k", type=int, default=4)
    p.add_argument("--reindex", action="store_true")
    a = p.parse_args()

    index = get_index(a.data, a.reindex)
    resp = index.as_query_engine(similarity_top_k=a.top_k).query(a.question)

    print(f"\nQ: {a.question}\nA: {resp}\n\nSources:")
    for n in resp.source_nodes:
        print(f"  {n.score:.3f}  {n.metadata.get('file_name')}  | {n.get_content()[:80]!r}")

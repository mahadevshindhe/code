"""Load the same chunks into Qdrant and pgvector; compare plain search, ACL-filtered search and latency.

Usage:  docker compose -f ../../00-setup/lab/docker-compose.yml up -d qdrant pgvector
        python qdrant_vs_pgvector.py
"""
import json
import statistics
import time
from pathlib import Path

import qdrant_client
from llama_index.core import Settings, SimpleDirectoryReader, StorageContext, VectorStoreIndex
from llama_index.core.node_parser import SentenceSplitter
from llama_index.core.schema import MetadataMode
from llama_index.core.vector_stores import FilterOperator, MetadataFilter, MetadataFilters
from llama_index.embeddings.ollama import OllamaEmbedding
from llama_index.vector_stores.postgres import PGVectorStore
from llama_index.vector_stores.qdrant import QdrantVectorStore

ROOT = Path(__file__).resolve().parents[2]
ACL = json.loads((ROOT / "data" / "acl.json").read_text())
Settings.embed_model = OllamaEmbedding(model_name="nomic-embed-text")
DIMS = 768
QUESTION = "What does the ACM-X300 sensor cost?"


def stores():
    # Filter semantics differ per store: for a list-valued field Qdrant wants IN (match-any),
    # pgvector wants ANY (jsonb ?| array). Always test ACL filters against the real store.
    yield "qdrant", FilterOperator.IN, QdrantVectorStore(client=qdrant_client.QdrantClient("localhost", port=6333),
                                      collection_name="compare")
    yield "pgvector", FilterOperator.ANY, PGVectorStore.from_params(
        host="localhost", port=5432, user="rag", password="rag", database="rag",
        table_name="compare", embed_dim=DIMS,
        hnsw_kwargs={"hnsw_m": 16, "hnsw_ef_construction": 64, "hnsw_ef_search": 40, "hnsw_dist_method": "vector_cosine_ops"},
    )


def load_nodes():
    docs = SimpleDirectoryReader(str(ROOT / "data" / "sample")).load_data()
    for d in docs:
        d.metadata["groups"] = ACL.get(d.metadata["file_name"], [])
    nodes = SentenceSplitter(chunk_size=256, chunk_overlap=25).get_nodes_from_documents(docs)
    for n, v in zip(nodes, Settings.embed_model.get_text_embedding_batch([n.get_content(MetadataMode.EMBED) for n in nodes])):
        n.embedding = v  # embed once, insert the same vectors into both stores: a fair comparison
    return nodes


def only_groups(groups, op):
    """ACL filter: chunk is visible if it shares at least one group with the user."""
    return MetadataFilters(filters=[MetadataFilter(key="groups", value=groups, operator=op)])


def timed(retriever, q, runs=20):
    ms = []
    for _ in range(runs):
        t = time.perf_counter()
        hits = retriever.retrieve(q)
        ms.append((time.perf_counter() - t) * 1000)
    return hits, statistics.median(ms)


if __name__ == "__main__":
    nodes = load_nodes()
    for name, op, store in stores():
        index = VectorStoreIndex(nodes, storage_context=StorageContext.from_defaults(vector_store=store))
        print(f"\n=== {name} ({len(nodes)} chunks)")
        for label, filters in [("no filter", None), ("user in [all-staff]", only_groups(["all-staff"], op)),
                               ("user in [sales]", only_groups(["sales"], op))]:
            hits, p50 = timed(index.as_retriever(similarity_top_k=3, filters=filters), QUESTION)
            top = hits[0].metadata["file_name"] if hits else "-"
            print(f"  {label:22} p50={p50:6.1f} ms (incl. query embedding)  top-1={top}")
    print("\nExpected: [all-staff] must NOT see products.md -> its answer about X300 price is unavailable. "
          "That is the ACL filter doing its job at retrieval time, not the LLM.")

"""Naive vs hybrid (BM25 + vector, RRF) vs hybrid + cross-encoder rerank, side by side.

Usage:  python hybrid_rerank.py               # retrieval only (fast): shows top-3 sources per pipeline
        python hybrid_rerank.py --answer      # also generate answers with llama3.2
In-memory vector index so the only variable is the retrieval strategy.
First run downloads BAAI/bge-reranker-v2-m3 (~2 GB); swap for BAAI/bge-reranker-base on small machines.
"""
import argparse
from pathlib import Path

from llama_index.core import Settings, SimpleDirectoryReader, VectorStoreIndex
from llama_index.core.node_parser import SentenceSplitter
from llama_index.core.postprocessor import SentenceTransformerRerank
from llama_index.core.query_engine import RetrieverQueryEngine
from llama_index.core.retrievers import QueryFusionRetriever
from llama_index.core.schema import QueryBundle
from llama_index.embeddings.ollama import OllamaEmbedding
from llama_index.llms.ollama import Ollama
from llama_index.retrievers.bm25 import BM25Retriever

DATA = Path(__file__).resolve().parents[2] / "data" / "sample"
Settings.llm = Ollama(model="llama3.2", request_timeout=120, temperature=0)
Settings.embed_model = OllamaEmbedding(model_name="nomic-embed-text")

QUESTIONS = [
    "What is form EXP-4471 for?",                  # exact ID -> BM25 helps
    "Which product speaks Modbus?",                 # keyword-ish
    "Can I fly premium economy to New York?",       # semantic: needs the >6h rule
    "What happens if I hand in receipts after three months?",  # paraphrase of '90 days'
]


def rrf(rankings: list[list[str]], k: int = 60) -> list[str]:
    """Reciprocal Rank Fusion: score(d) = sum over lists of 1 / (k + rank). Rank-based, so BM25 and
    cosine scores never need to be on the same scale. This is what mode='reciprocal_rerank' does."""
    scores: dict[str, float] = {}
    for ranking in rankings:
        for rank, doc in enumerate(ranking, start=1):
            scores[doc] = scores.get(doc, 0.0) + 1.0 / (k + rank)
    return sorted(scores, key=scores.get, reverse=True)


def build(nodes):
    index = VectorStoreIndex(nodes)  # embed once, reuse for every pipeline
    vector = index.as_retriever(similarity_top_k=20)
    bm25 = BM25Retriever.from_defaults(nodes=nodes, similarity_top_k=20)
    hybrid = QueryFusionRetriever(
        [vector, bm25], mode="reciprocal_rerank", similarity_top_k=20,
        num_queries=1,  # 1 = no LLM query rewriting; see query_transforms.py for >1
        use_async=False,
    )
    reranker = SentenceTransformerRerank(model="BAAI/bge-reranker-v2-m3", top_n=3)
    return {
        "naive (vector k=3)": RetrieverQueryEngine.from_args(index.as_retriever(similarity_top_k=3)),
        "hybrid (RRF k=3)": RetrieverQueryEngine.from_args(
            QueryFusionRetriever([vector, bm25], mode="reciprocal_rerank", similarity_top_k=3, num_queries=1, use_async=False)),
        "hybrid k=20 -> rerank 3": RetrieverQueryEngine.from_args(hybrid, node_postprocessors=[reranker]),
    }


if __name__ == "__main__":
    assert rrf([["a", "b", "c"], ["c", "a", "d"]])[:2] == ["a", "c"]  # in both lists near the top -> wins

    p = argparse.ArgumentParser()
    p.add_argument("--answer", action="store_true")
    a = p.parse_args()

    nodes = SentenceSplitter(chunk_size=256, chunk_overlap=25).get_nodes_from_documents(
        SimpleDirectoryReader(str(DATA)).load_data())
    engines = build(nodes)

    for q in QUESTIONS:
        print(f"\nQ: {q}")
        for name, engine in engines.items():
            if a.answer:
                resp = engine.query(q)
                srcs, text = resp.source_nodes, str(resp).replace("\n", " ")[:100]
            else:
                srcs, text = engine.retrieve(QueryBundle(q)), ""  # retrieve + rerank, no LLM call
            first = [s.get_content().strip().splitlines()[0][:40] for s in srcs[:3]]
            print(f"  {name:25} {first}  {text}")

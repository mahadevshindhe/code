"""Retrieval-only evaluation: hit rate@k and MRR against the golden set. No LLM judge needed -> fast, free, deterministic.

Usage:  python retrieval_metrics.py [--k 5]
Measures whether the expected source document shows up in the top-k for each answerable question.
Run it after every chunking / embedding / retriever change.
"""
import argparse
import json
from pathlib import Path

from llama_index.core import Settings, SimpleDirectoryReader, VectorStoreIndex
from llama_index.core.node_parser import SentenceSplitter
from llama_index.embeddings.ollama import OllamaEmbedding

HERE = Path(__file__).resolve().parent
DATA = HERE.parents[1] / "data" / "sample"
Settings.embed_model = OllamaEmbedding(model_name="nomic-embed-text")


def hit_rate(results: list[list[str]], expected: list[str]) -> float:
    """Share of questions whose expected source appears anywhere in the retrieved list."""
    return sum(exp in got for got, exp in zip(results, expected)) / len(expected)


def mrr(results: list[list[str]], expected: list[str]) -> float:
    """Mean Reciprocal Rank: 1/rank of the first correct hit (0 if missing). Rewards ranking it FIRST."""
    total = 0.0
    for got, exp in zip(results, expected):
        total += next((1 / r for r, s in enumerate(got, start=1) if s == exp), 0.0)
    return total / len(expected)


def load_golden():
    rows = [json.loads(line) for line in (HERE / "golden_set.jsonl").read_text(encoding="utf-8").splitlines() if line.strip()]
    return [r for r in rows if r["source"]]  # unanswerable questions have no expected source


if __name__ == "__main__":
    # self-check on a hand-computed example: ranks 1, 2, miss -> hit 2/3, MRR (1 + 0.5 + 0)/3
    got, exp = [["a", "b"], ["x", "b"], ["y", "z"]], ["a", "b", "c"]
    assert abs(hit_rate(got, exp) - 2 / 3) < 1e-9 and abs(mrr(got, exp) - 0.5) < 1e-9

    p = argparse.ArgumentParser()
    p.add_argument("--k", type=int, default=5)
    a = p.parse_args()

    golden = load_golden()
    docs = SimpleDirectoryReader(str(DATA)).load_data()
    retriever = VectorStoreIndex(SentenceSplitter(chunk_size=256).get_nodes_from_documents(docs)).as_retriever(similarity_top_k=a.k)

    # Here "source" is file-level. For finer signal, label the expected chunk/section and compare node ids.
    results = [[n.metadata["file_name"] for n in retriever.retrieve(r["question"])] for r in golden]
    expected = [r["source"] for r in golden]
    print(f"questions={len(golden)}  k={a.k}  hit_rate={hit_rate(results, expected):.2f}  MRR={mrr(results, expected):.2f}")
    for r, got in zip(golden, results):
        if r["source"] not in got[:1]:
            print(f"  not top-1: {r['id']} [{r['type']}] {r['question'][:55]} -> {got[:3]}")

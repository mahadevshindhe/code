"""End-to-end RAG evaluation with Ragas, using a local Ollama model as the judge. Doubles as a CI gate.

Usage:  python run_ragas.py --pipeline naive
        python run_ragas.py --pipeline hybrid-rerank --judge qwen2.5:7b --min-faithfulness 0.8
Exit code 1 if any metric is below its threshold -> drop it into CI (see eval-ci.yml).

Notes:
- Ragas' API moves fast; this targets ragas>=0.2 (EvaluationDataset, metric classes). Check its docs if imports fail.
- A 3B judge is noisy. Use the biggest model you can run as judge (qwen2.5:7b+), and spot-check 10 rows by hand.
"""
import argparse
import json
from pathlib import Path

from llama_index.core import Settings, SimpleDirectoryReader, VectorStoreIndex
from llama_index.core.node_parser import SentenceSplitter
from llama_index.core.postprocessor import SentenceTransformerRerank
from llama_index.core.query_engine import RetrieverQueryEngine
from llama_index.core.retrievers import QueryFusionRetriever
from llama_index.embeddings.ollama import OllamaEmbedding
from llama_index.llms.ollama import Ollama
from llama_index.retrievers.bm25 import BM25Retriever
from ragas import EvaluationDataset, evaluate
from ragas.embeddings import LlamaIndexEmbeddingsWrapper
from ragas.llms import LlamaIndexLLMWrapper
from ragas.metrics import Faithfulness, LLMContextPrecisionWithReference, LLMContextRecall, ResponseRelevancy

HERE = Path(__file__).resolve().parent
DATA = HERE.parents[1] / "data" / "sample"
Settings.llm = Ollama(model="llama3.2", request_timeout=180, temperature=0)
Settings.embed_model = OllamaEmbedding(model_name="nomic-embed-text")


def build_engine(kind: str):
    nodes = SentenceSplitter(chunk_size=256, chunk_overlap=25).get_nodes_from_documents(
        SimpleDirectoryReader(str(DATA)).load_data())
    index = VectorStoreIndex(nodes)
    if kind == "naive":
        return index.as_query_engine(similarity_top_k=4)
    hybrid = QueryFusionRetriever([index.as_retriever(similarity_top_k=20),
                                   BM25Retriever.from_defaults(nodes=nodes, similarity_top_k=20)],
                                  mode="reciprocal_rerank", similarity_top_k=20, num_queries=1, use_async=False)
    return RetrieverQueryEngine.from_args(
        hybrid, node_postprocessors=[SentenceTransformerRerank(model="BAAI/bge-reranker-v2-m3", top_n=4)])


def collect(engine, golden):
    """Run every golden question through the pipeline and record what Ragas needs."""
    rows = []
    for g in golden:
        resp = engine.query(g["question"])
        rows.append({
            "user_input": g["question"],
            "retrieved_contexts": [n.get_content() for n in resp.source_nodes],
            "response": str(resp),
            "reference": g["reference"],
        })
    return rows


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--pipeline", choices=["naive", "hybrid-rerank"], default="naive")
    p.add_argument("--judge", default="llama3.2", help="Ollama model used as LLM-as-judge")
    p.add_argument("--min-faithfulness", type=float, default=0.7)
    p.add_argument("--min-context-recall", type=float, default=0.7)
    a = p.parse_args()

    golden = [json.loads(l) for l in (HERE / "golden_set.jsonl").read_text(encoding="utf-8").splitlines() if l.strip()]
    rows = collect(build_engine(a.pipeline), golden)
    (HERE / f"answers-{a.pipeline}.jsonl").write_text("\n".join(json.dumps(r) for r in rows), encoding="utf-8")

    judge = LlamaIndexLLMWrapper(Ollama(model=a.judge, request_timeout=300, temperature=0))
    result = evaluate(
        dataset=EvaluationDataset.from_list(rows),
        metrics=[
            Faithfulness(),                      # generation: is every claim supported by the contexts?
            ResponseRelevancy(),                 # generation: does the answer address the question?
            LLMContextPrecisionWithReference(),  # retrieval: are relevant chunks ranked high?
            LLMContextRecall(),                  # retrieval: do contexts contain everything the reference needs?
        ],
        llm=judge,
        embeddings=LlamaIndexEmbeddingsWrapper(Settings.embed_model),
    )
    df = result.to_pandas()
    df.to_csv(HERE / f"ragas-{a.pipeline}.csv", index=False)

    scores = df.mean(numeric_only=True).to_dict()
    print(f"\npipeline={a.pipeline} judge={a.judge}")
    for k, v in scores.items():
        print(f"  {k:45} {v:.3f}")

    gates = {"faithfulness": a.min_faithfulness, "context_recall": a.min_context_recall}
    failed = [f"{m} {scores.get(m, 0):.2f} < {t}" for m, t in gates.items() if scores.get(m, 0) < t]
    if failed:
        print("EVAL GATE FAILED: " + "; ".join(failed))
        raise SystemExit(1)
    print("eval gate passed")

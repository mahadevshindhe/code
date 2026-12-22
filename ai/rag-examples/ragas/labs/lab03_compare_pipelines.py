"""Lab 03: an end-to-end A/B experiment. Two pipeline configurations, same golden set, results saved as CSV.

This is the loop you run before changing chunking, top_k, the prompt or the model.
"""

import asyncio
import os
import time

from ragas import Dataset, experiment
from ragas.backends import LocalCSVBackend
from ragas.metrics.collections import ContextRecall, FactualCorrectness, Faithfulness

from common import CORPUS, GOLDEN, Retriever, generate, judge_llm, require_key, table

CONFIGS = {"top_k=1": 1, "top_k=4": 4}
OUT_DIR = os.getenv("RESULTS_DIR", "results")


def build_experiment(retriever, llm, top_k):
    faithfulness, recall, correctness = Faithfulness(llm=llm), ContextRecall(llm=llm), FactualCorrectness(llm=llm)

    @experiment()
    async def rag_experiment(row):
        start = time.perf_counter()
        ids = retriever.search(row["user_input"], top_k)
        response = await generate(row["user_input"], ids)
        latency = time.perf_counter() - start
        contexts = [CORPUS[i] for i in ids]
        f, r, c = await asyncio.gather(
            faithfulness.ascore(user_input=row["user_input"], response=response, retrieved_contexts=contexts),
            recall.ascore(user_input=row["user_input"], retrieved_contexts=contexts, reference=row["reference"]),
            correctness.ascore(response=response, reference=row["reference"]),
        )
        return {**row, "retrieved_ids": ",".join(ids), "response": response, "latency_s": round(latency, 2),
                "faithfulness": f.value, "context_recall": r.value, "factual_correctness": c.value}

    return rag_experiment


async def main():
    require_key()
    retriever, llm = Retriever(), judge_llm()
    backend = LocalCSVBackend(root_dir=OUT_DIR)
    data = [{"user_input": g["user_input"], "reference": g["reference"]} for g in GOLDEN]
    dataset = Dataset(name="golden", backend=backend, data=data)

    summary = []
    for name, top_k in CONFIGS.items():
        result = await build_experiment(retriever, llm, top_k).arun(dataset, name=f"rag-{name}")
        rows = list(result)
        if len(rows) < len(data):
            # ragas logs a failed row and moves on; an average over fewer rows would mislead.
            raise SystemExit(f"{name}: only {len(rows)} of {len(data)} rows scored, see the warnings above")
        mean = lambda col: sum(float(r[col]) for r in rows) / len(rows)
        summary.append({"config": name, **{c: mean(c) for c in
                        ("faithfulness", "context_recall", "factual_correctness", "latency_s")}})

    print(table(summary, ["config", "faithfulness", "context_recall", "factual_correctness", "latency_s"]))
    print(f"\nPer-question rows: {OUT_DIR}/experiments/*.csv")


if __name__ == "__main__":
    asyncio.run(main())

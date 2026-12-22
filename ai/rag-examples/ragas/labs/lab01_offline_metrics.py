"""Lab 01: metrics that need no LLM. Runs without an API key.

Part A scores the retriever alone against labelled chunk ids.
Part B scores answers with lexical and embedding metrics, and shows what they miss.
"""

import asyncio

from ragas.dataset_schema import SingleTurnSample
from ragas.metrics import IDBasedContextPrecision, IDBasedContextRecall
from ragas.metrics.collections import NonLLMStringSimilarity, RougeScore, SemanticSimilarity

from common import GOLDEN, Retriever, embeddings, table


async def retrieval_sweep():
    retriever = Retriever()
    precision, recall = IDBasedContextPrecision(), IDBasedContextRecall()
    rows = []
    for k in (1, 2, 4):
        p = r = 0.0
        for g in GOLDEN:
            sample = SingleTurnSample(retrieved_context_ids=retriever.search(g["user_input"], k),
                                      reference_context_ids=g["reference_context_ids"])
            p += await precision.single_turn_ascore(sample)
            r += await recall.single_turn_ascore(sample)
        rows.append({"top_k": k, "id_precision": p / len(GOLDEN), "id_recall": r / len(GOLDEN)})
    print("== A. Retrieval only (labelled chunk ids, no LLM)")
    print(table(rows, ["top_k", "id_precision", "id_recall"]))


async def answer_metrics():
    reference = "The hotel cap in Paris is 260 EUR per night."
    candidates = {
        "verbatim": "The hotel cap in Paris is 260 EUR per night.",
        "paraphrase": "In Paris you may spend up to 260 euros a night on a hotel.",
        "wrong number": "The hotel cap in Paris is 180 EUR per night.",
        "off topic": "Laptops are replaced every 4 years.",
    }
    rouge, lev = RougeScore(), NonLLMStringSimilarity()
    semantic = SemanticSimilarity(embeddings=embeddings())
    rows = []
    for name, response in candidates.items():
        rows.append({
            "response": name,
            "rougeL_f1": (await rouge.ascore(reference=reference, response=response)).value,
            "levenshtein": (await lev.ascore(reference=reference, response=response)).value,
            "semantic": (await semantic.ascore(reference=reference, response=response)).value,
        })
    print("\n== B. Answer vs reference, no LLM")
    print(table(rows, ["response", "rougeL_f1", "levenshtein", "semantic"]))


if __name__ == "__main__":
    asyncio.run(retrieval_sweep())
    asyncio.run(answer_metrics())

"""Lab 02: the core LLM-judged RAG metrics, on five samples that are each broken in one known way.

Read the table column by column: every failure mode should light up a different metric.
"""

import asyncio

from ragas.metrics.collections import (
    AnswerRelevancy,
    ContextPrecisionWithReference,
    ContextRecall,
    FactualCorrectness,
    Faithfulness,
)

from common import CORPUS, embeddings, judge_llm, require_key, table

Q = "What is the hotel limit per night in Paris?"
REF = "The hotel cap in Paris is 260 EUR per night."

SAMPLES = [
    ("healthy", ["travel-04"],
     "The hotel limit in Paris is 260 EUR per night."),
    ("hallucination", ["travel-04"],
     "The hotel limit in Paris is 260 EUR per night, and breakfast is always included in that price."),
    ("bad retrieval", ["leave-01", "it-01"],
     "I don't know; the handbook excerpts do not cover hotel limits."),
    ("noisy ranking", ["it-02", "leave-02", "travel-04"],
     "The hotel limit in Paris is 260 EUR per night."),
    ("evasive answer", ["travel-04"],
     "Hotel policies vary by city, so check the travel policy before you book."),
]


async def score(llm, name, ctx_ids, response):
    contexts = [CORPUS[i] for i in ctx_ids]
    metrics = {
        "faithful": Faithfulness(llm=llm).ascore(user_input=Q, response=response, retrieved_contexts=contexts),
        "relevancy": AnswerRelevancy(llm=llm, embeddings=embeddings()).ascore(user_input=Q, response=response),
        "ctx_prec": ContextPrecisionWithReference(llm=llm).ascore(user_input=Q, reference=REF, retrieved_contexts=contexts),
        "ctx_recall": ContextRecall(llm=llm).ascore(user_input=Q, retrieved_contexts=contexts, reference=REF),
        "fact_f1": FactualCorrectness(llm=llm).ascore(response=response, reference=REF),
    }
    results = await asyncio.gather(*metrics.values())
    return {"sample": name, **{k: r.value for k, r in zip(metrics, results)}}


async def main():
    require_key()
    llm = judge_llm()
    rows = await asyncio.gather(*(score(llm, *s) for s in SAMPLES))
    print(table(rows, ["sample", "faithful", "relevancy", "ctx_prec", "ctx_recall", "fact_f1"]))


if __name__ == "__main__":
    asyncio.run(main())

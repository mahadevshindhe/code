"""Lab 05: Ragas as a CI quality gate. `pytest` fails the build when RAG quality drops below agreed thresholds.

The retrieval test needs no key and runs on every commit. The LLM-judged gate costs money and time,
so run it on pull requests that touch prompts, chunking, retrieval or the model.
"""

import asyncio
import os

import pytest
from ragas.metrics.collections import FactualCorrectness, Faithfulness

from common import CORPUS, GOLDEN, Retriever, generate, judge_llm

TOP_K = 4
THRESHOLDS = {"faithfulness": 0.85, "factual_correctness": 0.6}


@pytest.fixture(scope="module")
def retriever():
    return Retriever()


def test_retriever_finds_every_labelled_chunk(retriever):
    for g in GOLDEN:
        found = retriever.search(g["user_input"], TOP_K)
        missing = set(g["reference_context_ids"]) - set(found)
        assert not missing, f"{g['user_input']!r}: {sorted(missing)} not in top {TOP_K} {found}"


@pytest.mark.skipif(not os.getenv("ANTHROPIC_API_KEY"), reason="needs ANTHROPIC_API_KEY")
def test_answer_quality_gate(retriever):
    async def run():
        llm = judge_llm()
        faithfulness, correctness = Faithfulness(llm=llm), FactualCorrectness(llm=llm)

        async def one(g):
            ids = retriever.search(g["user_input"], TOP_K)
            response = await generate(g["user_input"], ids)
            f, c = await asyncio.gather(
                faithfulness.ascore(user_input=g["user_input"], response=response,
                                    retrieved_contexts=[CORPUS[i] for i in ids]),
                correctness.ascore(response=response, reference=g["reference"]),
            )
            return f.value, c.value

        return await asyncio.gather(*(one(g) for g in GOLDEN))

    scores = asyncio.run(run())
    means = {
        "faithfulness": sum(s[0] for s in scores) / len(scores),
        "factual_correctness": sum(s[1] for s in scores) / len(scores),
    }
    print(means)
    failed = {k: round(v, 2) for k, v in means.items() if v < THRESHOLDS[k]}
    assert not failed, f"below threshold {THRESHOLDS}: {failed}"

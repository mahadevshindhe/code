"""Shared pieces for every lab: a tiny corpus, a toy RAG pipeline, the Claude judge and local embeddings.

Everything a real system would get from a vector store and an app server is inlined here,
so each lab stays focused on the evaluation side.
"""

import asyncio
import os

import numpy as np
from anthropic import AsyncAnthropic
from fastembed import TextEmbedding
from ragas.embeddings.base import BaseRagasEmbedding
from ragas.llms import llm_factory

GENERATOR_MODEL = os.getenv("GENERATOR_MODEL", "claude-opus-5-5")
JUDGE_MODEL = os.getenv("JUDGE_MODEL", "claude-opus-5-5")
JUDGE_EFFORT = os.getenv("JUDGE_EFFORT", "low")
EMBED_MODEL = "BAAI/bge-small-en-v1.5"

# A fictional company handbook, one chunk per entry. Chunk ids make retrieval results readable.
CORPUS = {
    "travel-01": "Northwind employees book all flights through the TravelDesk portal. Bookings made elsewhere are not reimbursed.",
    "travel-02": "Economy class is the default for flights. Business class is allowed when a single flight segment is longer than 8 hours.",
    "travel-03": "The daily meal allowance is 60 EUR within the EU and 75 EUR outside the EU. Alcohol is never reimbursed.",
    "travel-04": "Hotel bookings must not exceed 180 EUR per night, except in London, Paris and New York where the cap is 260 EUR.",
    "expense-01": "Expense claims must be submitted within 30 days of the trip end date, with an itemised receipt for every item above 25 EUR.",
    "expense-02": "Claims above 2,000 EUR need approval from a director in addition to the line manager.",
    "leave-01": "Full-time employees receive 27 days of paid annual leave. Up to 5 unused days can be carried over to the next year.",
    "leave-02": "Parental leave is 16 weeks at full pay for every parent, taken within 12 months of the birth or adoption.",
    "it-01": "Laptops are replaced every 4 years. Lost devices must be reported to the IT service desk within 24 hours.",
    "it-02": "Personal devices may access email only through the managed Outlook app with a 6-digit PIN.",
}

# Golden set: question, a human-written reference answer and the chunks that hold it. This is what you curate and version.
GOLDEN = [
    {"user_input": "Can I fly business class to Singapore? The flight is 13 hours.",
     "reference": "Yes. Business class is allowed when a single flight segment is longer than 8 hours, and the flight must be booked through TravelDesk.",
     "reference_context_ids": ["travel-02", "travel-01"]},
    {"user_input": "What is the hotel limit per night in Paris?",
     "reference": "The hotel cap in Paris is 260 EUR per night.",
     "reference_context_ids": ["travel-04"]},
    {"user_input": "How long do I have to submit an expense claim?",
     "reference": "Within 30 days of the trip end date, with itemised receipts for every item above 25 EUR.",
     "reference_context_ids": ["expense-01"]},
    {"user_input": "Who approves a 3,500 EUR expense claim?",
     "reference": "Both the line manager and a director, because the claim is above 2,000 EUR.",
     "reference_context_ids": ["expense-02"]},
    {"user_input": "How many leave days can I carry over?",
     "reference": "Up to 5 unused days of annual leave can be carried over to the next year.",
     "reference_context_ids": ["leave-01"]},
    {"user_input": "What is the meal allowance in New York?",
     "reference": "75 EUR per day, because New York is outside the EU. Alcohol is not reimbursed.",
     "reference_context_ids": ["travel-03"]},
]


class FastEmbedEmbeddings(BaseRagasEmbedding):
    """Ragas embedding adapter over fastembed (ONNX, CPU). Anthropic has no embeddings endpoint."""

    def __init__(self, model_name: str = EMBED_MODEL):
        super().__init__()
        self._model = TextEmbedding(model_name, cache_dir=os.getenv("FASTEMBED_CACHE_PATH"))

    def embed_texts(self, texts, **kwargs):
        return [v.tolist() for v in self._model.embed(list(texts))]

    def embed_text(self, text, **kwargs):
        return self.embed_texts([text])[0]

    async def aembed_texts(self, texts, **kwargs):
        return await asyncio.to_thread(self.embed_texts, texts)

    async def aembed_text(self, text, **kwargs):
        return await asyncio.to_thread(self.embed_text, text)


_embeddings = None


def embeddings() -> FastEmbedEmbeddings:
    global _embeddings
    if _embeddings is None:
        _embeddings = FastEmbedEmbeddings()
    return _embeddings


class Retriever:
    """Dense retriever over CORPUS. Stands in for your vector database."""

    def __init__(self):
        self.ids = list(CORPUS)
        self.matrix = np.array(embeddings().embed_texts([CORPUS[i] for i in self.ids]))

    def search(self, query: str, top_k: int) -> list[str]:
        q = np.array(embeddings().embed_text(query))
        scores = self.matrix @ q  # bge vectors are normalised, so dot product is cosine
        return [self.ids[i] for i in np.argsort(-scores)[:top_k]]


_client = None


def client() -> AsyncAnthropic:
    global _client
    if _client is None:
        _client = AsyncAnthropic()  # reads ANTHROPIC_API_KEY
    return _client


async def generate(question: str, context_ids: list[str], system: str | None = None) -> str:
    """The 'G' in RAG: answer only from the retrieved chunks."""
    context = "\n".join(f"[{cid}] {CORPUS[cid]}" for cid in context_ids)
    msg = await client().messages.create(
        model=GENERATOR_MODEL,
        max_tokens=4000,
        output_config={"effort": "low"},
        system=system or (
            "You answer employee questions using only the handbook excerpts provided. "
            "If the excerpts do not contain the answer, say you don't know. Answer in at most two sentences."
        ),
        messages=[{"role": "user", "content": f"Handbook excerpts:\n{context}\n\nQuestion: {question}"}],
    )
    return "".join(b.text for b in msg.content if b.type == "text").strip()


def judge_llm():
    """Claude as the Ragas judge. Ragas 0.4 uses instructor JSON mode for Anthropic and sends no temperature."""
    # max_tokens covers thinking plus the JSON, so keep it well above the 1024 default.
    return llm_factory(JUDGE_MODEL, provider="anthropic", client=client(),
                       max_tokens=8000, output_config={"effort": JUDGE_EFFORT})


def require_key():
    if not os.getenv("ANTHROPIC_API_KEY"):
        raise SystemExit("ANTHROPIC_API_KEY is not set. Copy .env.example to .env and fill it in.")


def table(rows: list[dict], cols: list[str]) -> str:
    """Plain-text table, so the labs need no pandas display settings."""
    fmt = lambda v: f"{v:.2f}" if isinstance(v, float) else str(v)
    widths = {c: max(len(c), *(len(fmt(r[c])) for r in rows)) for c in cols}
    line = lambda r: "  ".join(fmt(r[c]).ljust(widths[c]) for c in cols)
    return "\n".join([line({c: c for c in cols}), *(line(r) for r in rows)])

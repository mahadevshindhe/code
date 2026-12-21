"""The same pipeline with no framework: ~80 lines, every step visible.

Read this next to naive_rag.py — LlamaIndex does exactly these steps for you.
Usage:  python rag_from_scratch.py "What is the meal allowance when travelling?"
Handles .md / .txt only (PDF parsing is module 03).
"""
import sys
from pathlib import Path

import ollama
from qdrant_client import QdrantClient
from qdrant_client.models import Distance, PointStruct, VectorParams

DATA = Path(__file__).resolve().parents[2] / "data" / "sample"
COLLECTION = "scratch_docs"
EMBED_MODEL, CHAT_MODEL, DIMS = "nomic-embed-text", "llama3.2", 768


# 1. LOAD + 2. CHUNK -------------------------------------------------------
def chunk(text: str, size: int = 800, overlap: int = 100) -> list[str]:
    """Fixed-size character windows with overlap (the baseline strategy from module 03)."""
    step = size - overlap
    return [text[i:i + size] for i in range(0, max(len(text) - overlap, 1), step)]


def load_chunks() -> list[dict]:
    out = []
    for f in sorted(DATA.glob("*.md")) + sorted(DATA.glob("*.txt")):
        for i, c in enumerate(chunk(f.read_text(encoding="utf-8"))):
            out.append({"text": c, "source": f.name, "chunk": i})
    return out


# 3. EMBED ------------------------------------------------------------------
def embed(texts: list[str], kind: str) -> list[list[float]]:
    prefix = "search_document: " if kind == "doc" else "search_query: "  # nomic task prefixes
    return ollama.embed(model=EMBED_MODEL, input=[prefix + t for t in texts])["embeddings"]


# 4. INDEX ------------------------------------------------------------------
def build_index(client: QdrantClient) -> None:
    chunks = load_chunks()
    if client.collection_exists(COLLECTION):
        client.delete_collection(COLLECTION)
    client.create_collection(COLLECTION, vectors_config=VectorParams(size=DIMS, distance=Distance.COSINE))
    vectors = embed([c["text"] for c in chunks], kind="doc")
    client.upsert(COLLECTION, points=[PointStruct(id=i, vector=v, payload=c)
                                      for i, (v, c) in enumerate(zip(vectors, chunks))])
    print(f"Indexed {len(chunks)} chunks")


# 5. RETRIEVE ---------------------------------------------------------------
def retrieve(client: QdrantClient, question: str, k: int = 4):
    qvec = embed([question], kind="query")[0]
    return client.query_points(COLLECTION, query=qvec, limit=k, with_payload=True).points


# 6. AUGMENT + 7. GENERATE --------------------------------------------------
PROMPT = """You are a helpful assistant. Answer ONLY from the numbered context below.
Cite sources as [n]. If the context does not contain the answer, reply exactly: I don't know.

{context}

Question: {question}
Answer:"""


def answer(question: str, hits) -> str:
    context = "\n\n".join(f"[{i + 1}] ({h.payload['source']})\n{h.payload['text']}" for i, h in enumerate(hits))
    r = ollama.chat(model=CHAT_MODEL, messages=[{"role": "user", "content": PROMPT.format(context=context, question=question)}],
                    options={"temperature": 0})
    return r["message"]["content"]


if __name__ == "__main__":
    assert chunk("abcdefghij", size=4, overlap=1) == ["abcd", "defg", "ghij"], "chunker overlap is broken"

    question = " ".join(sys.argv[1:]) or "What is the meal allowance when travelling?"
    client = QdrantClient("localhost", port=6333)
    if not client.collection_exists(COLLECTION):
        build_index(client)

    hits = retrieve(client, question)
    print(f"Q: {question}\n\n{answer(question, hits)}\n\nRetrieved:")
    for i, h in enumerate(hits, 1):
        print(f"  [{i}] {h.score:.3f} {h.payload['source']}#{h.payload['chunk']}")

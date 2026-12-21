"""Embeddings + cosine similarity, and where they beat (and lose to) lexical matching.

Usage:  python similarity.py
Needs:  ollama pull nomic-embed-text
"""
import numpy as np
import ollama

SENTENCES = [
    "How many vacation days do I get per year?",          # 0 \ paraphrases: no shared keywords
    "Employees receive 24 days of paid annual leave.",    # 1 /
    "Submit expenses using form EXP-4471.",               # 2 \ exact ID
    "Which form is EXP-4471?",                            # 3 /
    "The ACM-X200 sensor is rated IP67.",                 # 4    unrelated topic
]


def embed(texts):
    # nomic-embed-text was trained with task prefixes; using them measurably improves retrieval.
    return np.array(ollama.embed(model="nomic-embed-text", input=texts)["embeddings"])


def cosine_matrix(vectors):
    unit = vectors / np.linalg.norm(vectors, axis=1, keepdims=True)
    return unit @ unit.T  # cosine = dot product of unit vectors


def jaccard(a, b):
    """Toy lexical similarity: share of overlapping words. Stand-in for BM25's intuition."""
    wa, wb = set(a.lower().split()), set(b.lower().split())
    return len(wa & wb) / len(wa | wb)


if __name__ == "__main__":
    vecs = embed([f"search_document: {s}" for s in SENTENCES])
    print(f"{len(SENTENCES)} sentences -> vectors of {vecs.shape[1]} dims\n")

    sim = cosine_matrix(vecs)
    assert np.allclose(np.diag(sim), 1.0), "a vector must be identical to itself"

    print("Cosine similarity (semantic)")
    print("     " + "  ".join(f"[{i}]" for i in range(len(SENTENCES))))
    for i, row in enumerate(sim):
        print(f"[{i}] " + "  ".join(f"{v:.2f}" for v in row))

    print("\nSemantic vs lexical on the two interesting pairs:")
    for i, j, label in [(0, 1, "paraphrase"), (2, 3, "exact ID")]:
        print(f"  {label:10}  cosine={sim[i, j]:.2f}  jaccard={jaccard(SENTENCES[i], SENTENCES[j]):.2f}")

    print("\nWhat to notice:")
    print("  - Paraphrase pair: high cosine, ~0 word overlap -> embeddings catch meaning.")
    print("  - Exact-ID pair: lexical overlap is the strong signal; IDs are why hybrid search exists (module 05).")

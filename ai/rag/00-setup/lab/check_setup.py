"""Smoke-test the local stack: Ollama chat + embeddings, Qdrant, Python packages.

Usage:  python check_setup.py
Each check prints OK/FAIL independently so one broken piece doesn't hide the others.
"""
import importlib

CHECKS = []


def check(name):
    def wrap(fn):
        CHECKS.append((name, fn))
        return fn
    return wrap


@check("python packages")
def _packages():
    for mod in ["llama_index.core", "qdrant_client", "ollama", "numpy"]:
        importlib.import_module(mod)
    return "core packages import"


@check("ollama chat (llama3.2)")
def _chat():
    import ollama
    reply = ollama.chat(model="llama3.2", messages=[{"role": "user", "content": "Reply with one word: hello"}])
    return reply["message"]["content"].strip()[:40]


@check("ollama embeddings (nomic-embed-text)")
def _embed():
    import ollama
    vec = ollama.embed(model="nomic-embed-text", input=["hello world"])["embeddings"][0]
    assert len(vec) == 768, f"expected 768 dims, got {len(vec)}"
    return f"{len(vec)} dims"


@check("qdrant (localhost:6333)")
def _qdrant():
    from qdrant_client import QdrantClient
    names = [c.name for c in QdrantClient("localhost", port=6333).get_collections().collections]
    return f"collections: {names or 'none yet'}"


if __name__ == "__main__":
    failed = 0
    for name, fn in CHECKS:
        try:
            print(f"OK   {name:40} {fn()}")
        except Exception as e:  # report every failure, keep going
            failed += 1
            print(f"FAIL {name:40} {type(e).__name__}: {e}")
    raise SystemExit(1 if failed else 0)

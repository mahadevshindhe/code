"""Why RAG: the same question with and without retrieved context.

Usage:  python grounding_demo.py
The model has never seen Acme's handbook, so without context it either refuses or invents an answer.
"""
from pathlib import Path

import ollama

HANDBOOK = Path(__file__).resolve().parents[2] / "data" / "sample" / "handbook.md"
QUESTION = "How many days of paid annual leave do Acme employees get, and how many can be carried over?"


def ask(prompt, temperature=0.0):
    # temperature 0 = most deterministic; raise it to see answers drift run to run.
    r = ollama.chat(model="llama3.2", messages=[{"role": "user", "content": prompt}],
                    options={"temperature": temperature})
    return r["message"]["content"].strip()


if __name__ == "__main__":
    print("=== Without context (pure LLM memory) ===")
    print(ask(QUESTION))

    # "Retrieval" by hand: we already know which section answers it. Module 02 automates this.
    context = HANDBOOK.read_text(encoding="utf-8").split("## 2.")[0]
    grounded = (
        "Answer ONLY from the context. If the answer is not there, say \"I don't know\".\n\n"
        f"Context:\n{context}\n\nQuestion: {QUESTION}"
    )
    print("\n=== With context (RAG in one prompt) ===")
    print(ask(grounded))

    print(f"\nContext was ~{len(context) // 4} tokens (rule of thumb: 1 token ≈ 4 English chars).")

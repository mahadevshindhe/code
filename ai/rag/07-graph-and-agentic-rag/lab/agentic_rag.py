"""Agentic RAG without a framework: router + corrective retrieval loop + text-to-SQL tool, all bounded.

Usage:  python agentic_rag.py "How many sensors did we sell in Q3 and what is the X300 warranty?"
        python agentic_rag.py "What is the parental leave for the secondary caregiver?"

Pattern (Corrective RAG / CRAG, simplified):
  1. ROUTE   — LLM picks tools: docs (vector search) and/or sql (sales DB)
  2. RETRIEVE
  3. GRADE   — LLM grades each chunk relevant / not
  4. If nothing relevant: REWRITE the query and retry (max MAX_RETRIES)
  5. GENERATE from graded evidence only, or say "I don't know"
Written by hand on purpose: every LLM decision is visible. LangGraph/LlamaIndex agents wrap the same loop.
"""
import json
import sqlite3
import sys
from pathlib import Path

from llama_index.core import Settings, SimpleDirectoryReader, VectorStoreIndex
from llama_index.embeddings.ollama import OllamaEmbedding
from llama_index.llms.ollama import Ollama

DATA = Path(__file__).resolve().parents[2] / "data" / "sample"
Settings.llm = Ollama(model="qwen2.5:7b", request_timeout=180, temperature=0)
Settings.embed_model = OllamaEmbedding(model_name="nomic-embed-text")
MAX_RETRIES = 2  # bound the loop: agents must have a step budget

retriever = VectorStoreIndex.from_documents(SimpleDirectoryReader(str(DATA)).load_data()).as_retriever(similarity_top_k=4)


# --- structured data tool -------------------------------------------------
def sales_db() -> sqlite3.Connection:
    db = sqlite3.connect(":memory:")
    db.execute("CREATE TABLE sales (product TEXT, quarter TEXT, units INTEGER, revenue_eur REAL)")
    db.executemany("INSERT INTO sales VALUES (?,?,?,?)", [
        ("ACM-X200", "2026-Q3", 1200, 418800), ("ACM-X300", "2026-Q3", 450, 238050),
        ("ACM-GW10", "2026-Q3", 80, 95200), ("ACM-X200", "2026-Q2", 950, 331550),
    ])
    return db


DB = sales_db()
SCHEMA = "sales(product TEXT, quarter TEXT like '2026-Q3', units INTEGER, revenue_eur REAL)"


def run_sql(question: str) -> str:
    sql = ask(f"Write ONE SQLite SELECT for this schema: {SCHEMA}\nQuestion: {question}\n"
              "Return only SQL, no markdown.").strip().strip("`").removeprefix("sql").strip()
    if not sql.lower().startswith("select") or ";" in sql.rstrip(";"):
        return f"refused non-SELECT or multi-statement SQL: {sql!r}"  # guardrail: read-only, single statement
    try:
        return f"SQL: {sql}\nROWS: {DB.execute(sql).fetchall()}"
    except sqlite3.Error as e:
        return f"SQL error: {e}"


# --- LLM helpers ------------------------------------------------------------
def ask(prompt: str) -> str:
    return Settings.llm.complete(prompt).text


def ask_json(prompt: str, default):
    try:
        return json.loads(ask(prompt + "\nRespond with JSON only.").strip().strip("`").removeprefix("json"))
    except json.JSONDecodeError:
        return default  # small models break JSON; fall back instead of crashing the loop


# --- the agent loop ---------------------------------------------------------
def route(question: str) -> list[str]:
    r = ask_json(
        'Tools: "docs" = company handbook and product catalog (policies, specs, prices); '
        '"sql" = sales table (units sold, revenue per product per quarter).\n'
        f'Which tools are needed for: "{question}"? Format: {{"tools": ["docs", "sql"]}}',
        default={"tools": ["docs"]})
    return [t for t in r.get("tools", []) if t in ("docs", "sql")] or ["docs"]


def grade(question: str, chunk: str) -> bool:
    r = ask_json(f'Question: "{question}"\nDocument: "{chunk[:1500]}"\n'
                 'Does the document contain information that helps answer the question? {"relevant": true|false}',
                 default={"relevant": True})
    return bool(r.get("relevant"))


def corrective_docs(question: str) -> list[str]:
    query = question
    for attempt in range(MAX_RETRIES + 1):
        chunks = [n.get_content() for n in retriever.retrieve(query)]
        relevant = [c for c in chunks if grade(question, c)]
        print(f"  [docs] attempt {attempt + 1}: query={query!r} -> {len(relevant)}/{len(chunks)} relevant")
        if relevant:
            return relevant
        query = ask(f"Rewrite this search query to find it in a company handbook or product catalog. "
                    f"Return only the query.\n{question}").strip()
    return []


def answer(question: str) -> str:
    tools = route(question)
    print(f"  [route] {tools}")
    evidence = []
    if "docs" in tools:
        evidence += [f"[doc] {c}" for c in corrective_docs(question)]
    if "sql" in tools:
        result = run_sql(question)
        print(f"  [sql] {result.splitlines()[0]}")
        evidence.append(f"[sql] {result}")
    if not evidence:
        return "I don't know — no relevant evidence found."
    return ask("Answer using ONLY the evidence. Cite [doc] or [sql]. If evidence is insufficient, say what is missing.\n\n"
               + "\n\n".join(evidence) + f"\n\nQuestion: {question}")


if __name__ == "__main__":
    q = " ".join(sys.argv[1:]) or "How many ACM-X300 units did we sell in 2026-Q3, and what is its warranty?"
    print(f"Q: {q}")
    print(f"\nA: {answer(q)}")

# 07 — Graph RAG & Agentic RAG (Day 7)

## Concepts
- **GraphRAG**: extract entities/relations into a knowledge graph (Neo4j), retrieve via graph traversal + community summaries.
  Wins on multi-hop and "summarize the whole corpus" questions. Costs: expensive LLM extraction at ingest.
- **Agentic RAG**: the LLM decides *whether*, *where*, and *how many times* to retrieve (tools: vector search, SQL, web, APIs).
  Patterns: router, ReAct loop, self-RAG / corrective RAG (grade retrieved docs, retry).
- **MCP (Model Context Protocol)**: standard way to expose retrieval/tools to agents.
- **Text-to-SQL / structured RAG**: for questions over tables, query the DB instead of embedding it.

## Architect takeaways
| Question type | Approach |
|---|---|
| Fact lookup in docs | Classic RAG |
| Multi-hop relationships, global summaries | GraphRAG |
| Needs several sources / actions | Agentic RAG |
| Aggregations over structured data | Text-to-SQL |
- Agents trade predictability and latency for flexibility — bound them (max steps, timeouts, allow-listed tools).

## Lab
Run LightRAG (or LlamaIndex `PropertyGraphIndex`) with Neo4j on the same corpus. Ask a multi-hop question both ways.

| File | What it shows |
|---|---|
| [`lab/graph_rag.py`](lab/graph_rag.py) | `PropertyGraphIndex` on Neo4j: LLM extracts (subject, relation, object) triples from the sample handbook; compares vector vs graph answers on 2- and 3-hop questions |
| [`lab/agentic_rag.py`](lab/agentic_rag.py) | Hand-written agent loop: **route** (docs / SQL) → retrieve → **grade** chunks → **rewrite & retry** (max 2) → answer from graded evidence. Includes a read-only text-to-SQL tool over an in-memory sales table |
| [`lab/mcp_server.py`](lab/mcp_server.py) | Retrieval exposed as an MCP tool (`search_docs`) + resource (`docs://list`) with FastMCP — plug into Claude Code or any MCP client |

```
docker compose -f 00-setup/lab/docker-compose.yml up -d neo4j
ollama pull qwen2.5:7b                         # 3B models extract graphs and follow JSON poorly
python 07-graph-and-agentic-rag/lab/graph_rag.py --build
python 07-graph-and-agentic-rag/lab/agentic_rag.py "How many ACM-X300 units did we sell in 2026-Q3, and what is its warranty?"
claude mcp add acme-docs -- python <abs-path>/07-graph-and-agentic-rag/lab/mcp_server.py
```

### What the graph looks like (from `data/sample/handbook.md`)
```
(Priya Raman)-[LEADS]->(Platform team)-[OWNS]->(Billing Service)-[STORES_INVOICES_IN]->(PostgreSQL 16)
                                     └─[OWNS]->(Identity Service)<-[CO_OWNS]-(Security team)<-[LEADS]-(Marco Bianchi)
```
"Which database does Priya's team use?" needs three hops. Vector search must retrieve all three sentences in the
top-k by similarity to the question; graph traversal walks the edges from `Priya Raman` instead.
Inspect in Neo4j Browser: `MATCH p=(:__Entity__ {name:"Priya Raman"})-[*1..3]->() RETURN p`.

### Corrective RAG loop (as in `agentic_rag.py`)
```
question ─▶ route ─┬─▶ docs: retrieve ─▶ grade ─▶ any relevant? ─no─▶ rewrite query ─┐ (≤ 2 retries)
                   │                                    │yes                         │
                   │                                    ▼                            │
                   └─▶ sql: generate SELECT ─▶ guard (read-only) ─▶ rows ─▶ answer from evidence only
```
Guardrails used, and why each matters in production:
| Guardrail | Prevents |
|---|---|
| `MAX_RETRIES` step budget | Infinite loops, runaway cost |
| Tool allow-list in `route()` | LLM inventing tools |
| SQL: single `SELECT` only (+ read-only DB user in prod) | `DROP TABLE` via prompt injection |
| JSON fallback defaults | Small models breaking the loop with malformed JSON |
| "Answer only from evidence" | Mixing retrieved facts with model memory |

### LightRAG alternative
```python
from lightrag import LightRAG, QueryParam
rag = LightRAG(working_dir="./lightrag", llm_model_func=..., embedding_func=...)  # Ollama helpers ship with LightRAG
rag.insert(open("data/sample/handbook.md").read())
rag.query("Who leads the team that owns the Billing Service?", param=QueryParam(mode="hybrid"))  # local | global | hybrid
```
`local` = entity neighbourhood, `global` = community summaries ("what are the main themes?"), `hybrid` = both.

## Go deeper
- Microsoft GraphRAG paper + repo; LightRAG repo; LangGraph tutorials (Corrective RAG, Self-RAG); Neo4j GenAI docs.

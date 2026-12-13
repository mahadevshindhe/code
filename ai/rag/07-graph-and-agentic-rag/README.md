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

## Go deeper
- Microsoft GraphRAG paper + repo; LightRAG repo; LangGraph tutorials (Corrective RAG, Self-RAG); Neo4j GenAI docs.

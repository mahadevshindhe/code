# 00 — Setup (½ day)

## Install
1. **Ollama** — https://ollama.com → then:
   ```
   ollama pull llama3.2          # 3B chat model, runs on CPU
   ollama pull nomic-embed-text  # embedding model (768 dims)
   ```
   Optional bigger model for better answers / judging (module 06): `ollama pull qwen2.5:7b`.
2. **Docker** → infrastructure from [`lab/docker-compose.yml`](lab/docker-compose.yml):
   ```
   cd 00-setup/lab
   docker compose up -d qdrant          # needed from module 02
   docker compose up -d pgvector neo4j  # only for modules 04 and 07
   ```
   Qdrant dashboard: http://localhost:6333/dashboard · Neo4j browser: http://localhost:7474
3. **Python 3.11+** venv (one venv at the `rag/` root, shared by all modules):
   ```
   python -m venv .venv && .venv\Scripts\activate
   pip install -r 00-setup/lab/requirements.txt
   ```
   The requirements file is grouped by module — comment out the later groups if you only want the fast track's first days.
4. Optional (Java path): Spring Boot 3.4+ with Spring AI 1.0 — see [`08-production-architecture/lab/spring-ai/`](../08-production-architecture/lab/spring-ai/).

## Lab files
| File | Purpose |
|---|---|
| `lab/docker-compose.yml` | Qdrant, pgvector, Neo4j (with APOC) with persistent volumes |
| `lab/requirements.txt` | All Python deps for modules 01–08, grouped by module |
| `lab/check_setup.py` | Smoke test: Ollama chat, Ollama embeddings (asserts 768 dims), Qdrant, imports |

## Troubleshooting
| Symptom | Fix |
|---|---|
| `ConnectionError` to `localhost:11434` | Ollama app not running → start it, or `ollama serve` |
| `model "llama3.2" not found` | `ollama pull llama3.2` |
| LLM calls time out on CPU | Raise `request_timeout` (labs use 120 s) or use a smaller model (`llama3.2:1b`) |
| Qdrant connection refused | `docker compose ps` — container not up, or port 6333 already in use |
| Neo4j `apoc` procedure not found | The `NEO4J_PLUGINS` env var downloads APOC on first start; wait and check `docker compose logs neo4j` |

## Done when
- `python 00-setup/lab/check_setup.py` prints four `OK` lines.
- Qdrant dashboard opens.

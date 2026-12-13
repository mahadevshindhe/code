# 00 — Setup (½ day)

## Install
1. **Ollama** — https://ollama.com → then:
   ```
   ollama pull llama3.2          # 3B chat model, runs on CPU
   ollama pull nomic-embed-text  # embedding model
   ```
2. **Docker** → Qdrant:
   ```
   docker run -d -p 6333:6333 -v qdrant_data:/qdrant/storage qdrant/qdrant
   ```
   Dashboard: http://localhost:6333/dashboard
3. **Python 3.11+** venv:
   ```
   python -m venv .venv && .venv\Scripts\activate
   pip install llama-index llama-index-llms-ollama llama-index-embeddings-ollama \
               llama-index-vector-stores-qdrant qdrant-client docling ragas
   ```
4. Optional (Java path): Spring Boot 3 + `spring-ai-ollama` + `spring-ai-qdrant-store` starters.

## Done when
- `ollama run llama3.2 "hello"` answers.
- Qdrant dashboard opens.
- `python -c "import llama_index, qdrant_client"` succeeds.

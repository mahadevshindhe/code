"""Expose RAG retrieval as an MCP tool so any MCP client (Claude Desktop/Code, IDE agents) can search your corpus.

Usage (stdio transport — the client starts this process):
  Claude Code:  claude mcp add acme-docs -- python C:/path/to/07-graph-and-agentic-rag/lab/mcp_server.py
  Inspector:    npx @modelcontextprotocol/inspector python mcp_server.py

The server returns chunks + sources; the *client's* LLM does the generation. That keeps retrieval
(and its ACLs) in your service and the model swappable.
"""
from pathlib import Path

from llama_index.core import Settings, SimpleDirectoryReader, VectorStoreIndex
from llama_index.embeddings.ollama import OllamaEmbedding
from mcp.server.fastmcp import FastMCP

DATA = Path(__file__).resolve().parents[2] / "data" / "sample"
Settings.embed_model = OllamaEmbedding(model_name="nomic-embed-text")
Settings.llm = None  # retrieval only; no LLM on the server side

index = VectorStoreIndex.from_documents(SimpleDirectoryReader(str(DATA)).load_data())
mcp = FastMCP("acme-docs")


@mcp.tool()
def search_docs(query: str, top_k: int = 4) -> list[dict]:
    """Search Acme's employee handbook and product catalog. Returns the most relevant passages with their source file."""
    top_k = max(1, min(top_k, 10))  # clients pass arbitrary ints; cap the work per call
    return [
        {"source": n.metadata.get("file_name"), "score": round(n.score or 0, 3), "text": n.get_content()}
        for n in index.as_retriever(similarity_top_k=top_k).retrieve(query)
    ]


@mcp.resource("docs://list")
def list_docs() -> str:
    """Names of the indexed documents."""
    return "\n".join(sorted(p.name for p in DATA.iterdir() if p.is_file()))


if __name__ == "__main__":
    mcp.run()  # stdio by default

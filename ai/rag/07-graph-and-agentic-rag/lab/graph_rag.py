"""GraphRAG with LlamaIndex PropertyGraphIndex + Neo4j, compared with plain vector RAG on multi-hop questions.

Usage:  docker compose -f ../../00-setup/lab/docker-compose.yml up -d neo4j
        python graph_rag.py --build      # LLM extracts entities/relations (slow: one LLM call per chunk)
        python graph_rag.py              # query only
Then open http://localhost:7474 and run:  MATCH (n)-[r]->(m) RETURN n, r, m LIMIT 100
"""
import argparse
from pathlib import Path

from llama_index.core import PropertyGraphIndex, Settings, SimpleDirectoryReader, VectorStoreIndex
from llama_index.core.indices.property_graph import SimpleLLMPathExtractor
from llama_index.embeddings.ollama import OllamaEmbedding
from llama_index.graph_stores.neo4j import Neo4jPropertyGraphStore
from llama_index.llms.ollama import Ollama

DATA = Path(__file__).resolve().parents[2] / "data" / "sample"
# Extraction quality depends heavily on the LLM; qwen2.5:7b is noticeably better than llama3.2 (3B) here.
Settings.llm = Ollama(model="qwen2.5:7b", request_timeout=300, temperature=0)
Settings.embed_model = OllamaEmbedding(model_name="nomic-embed-text")

QUESTIONS = [
    "Who leads the team that owns the Billing Service?",                       # 2 hops
    "Which database does the service owned by Priya Raman's team use?",       # 3 hops
    "Which teams are involved with the Identity Service and who leads them?",  # fan-out
]


def graph_store():
    return Neo4jPropertyGraphStore(username="neo4j", password="ragpassword", url="bolt://localhost:7687")


def build():
    docs = SimpleDirectoryReader(str(DATA)).load_data()
    return PropertyGraphIndex.from_documents(
        docs,
        property_graph_store=graph_store(),
        kg_extractors=[SimpleLLMPathExtractor(max_paths_per_chunk=20)],  # (subject, relation, object) triples
        embed_kg_nodes=True,  # entity embeddings let queries find a starting node by meaning
        show_progress=True,
    )


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--build", action="store_true")
    a = p.parse_args()

    graph_index = build() if a.build else PropertyGraphIndex.from_existing(property_graph_store=graph_store())
    vector_engine = VectorStoreIndex.from_documents(SimpleDirectoryReader(str(DATA)).load_data()).as_query_engine(similarity_top_k=3)
    # include_text=True sends the source chunk text along with the matched triples
    graph_engine = graph_index.as_query_engine(include_text=True)

    for q in QUESTIONS:
        print(f"\nQ: {q}")
        print(f"  vector: {str(vector_engine.query(q)).strip()[:160]}")
        g = graph_engine.query(q)
        print(f"  graph : {str(g).strip()[:160]}")
        print(f"  paths : {[n.get_content()[:70] for n in g.source_nodes[:3]]}")

"""Index one corpus with several chunkers and compare retrieval on the same questions.

Usage:  python chunking_compare.py [--data DIR] [--semantic]
Uses in-memory indexes (no Qdrant needed) so the only variable is the chunker.
Look at: chunk counts, which source wins top-1, and the score gap between #1 and #2.
"""
import argparse
from pathlib import Path

from llama_index.core import Settings, SimpleDirectoryReader, VectorStoreIndex
from llama_index.core.node_parser import (
    MarkdownNodeParser,
    SemanticSplitterNodeParser,
    SentenceSplitter,
)
from llama_index.embeddings.ollama import OllamaEmbedding

Settings.embed_model = OllamaEmbedding(model_name="nomic-embed-text")
DEFAULT_DATA = Path(__file__).resolve().parents[2] / "data" / "sample"

QUESTIONS = [
    "How many unused leave days can be carried over?",
    "What is the hotel limit before director approval is needed?",
    "Which sensor supports Modbus?",
    "How long does the gateway buffer readings when offline?",
    "What is the response time of the Enterprise support tier?",
]


def chunkers(semantic: bool):
    c = {
        "fixed-256": SentenceSplitter(chunk_size=256, chunk_overlap=25),
        "fixed-1024": SentenceSplitter(chunk_size=1024, chunk_overlap=100),
        "markdown-heading": MarkdownNodeParser(),  # one node per heading section
    }
    if semantic:  # embeds every sentence at ingest -> slow, but splits on topic shifts
        c["semantic"] = SemanticSplitterNodeParser(buffer_size=1, breakpoint_percentile_threshold=95,
                                                   embed_model=Settings.embed_model)
    return c


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--data", type=Path, default=DEFAULT_DATA)
    p.add_argument("--semantic", action="store_true", help="also run the (slow) semantic splitter")
    a = p.parse_args()

    docs = SimpleDirectoryReader(str(a.data)).load_data()
    for name, parser in chunkers(a.semantic).items():
        nodes = parser.get_nodes_from_documents(docs)
        sizes = [len(n.get_content()) for n in nodes]
        retriever = VectorStoreIndex(nodes).as_retriever(similarity_top_k=2)
        print(f"\n=== {name}: {len(nodes)} chunks, avg {sum(sizes) // len(sizes)} chars, max {max(sizes)}")
        for q in QUESTIONS:
            hits = retriever.retrieve(q)
            gap = hits[0].score - hits[1].score if len(hits) > 1 else 0
            first_line = hits[0].get_content().strip().splitlines()[0][:60]
            print(f"  {hits[0].score:.3f} (gap {gap:+.3f})  {q[:45]:45} -> {first_line!r}")

"""Production-shaped ingestion: incremental upserts, deletes, metadata, ACLs, contextual headers.

Usage:  python incremental_ingest.py [--data DIR]
Run it twice: the second run embeds nothing. Edit one file and run again: only that file is re-embedded.
Delete a file and run again: its chunks disappear from Qdrant.

How: LlamaIndex IngestionPipeline + a docstore that remembers each document's hash
(DocstoreStrategy.UPSERTS_AND_DELETE). File path = document id (filename_as_id=True).
"""
import argparse
import json
from datetime import datetime, timezone
from pathlib import Path

import qdrant_client
from llama_index.core import SimpleDirectoryReader
from llama_index.core.ingestion import DocstoreStrategy, IngestionPipeline
from llama_index.core.node_parser import MarkdownNodeParser, SentenceSplitter
from llama_index.core.schema import TransformComponent
from llama_index.core.storage.docstore import SimpleDocumentStore
from llama_index.embeddings.ollama import OllamaEmbedding
from llama_index.vector_stores.qdrant import QdrantVectorStore

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_DATA = ROOT / "data" / "sample"
ACL = json.loads((ROOT / "data" / "acl.json").read_text())
STATE = Path(__file__).resolve().parent / "pipeline_state"  # docstore with doc hashes
COLLECTION = "docs_incremental"


def add_metadata(doc):
    """Metadata captured at ingest is what later enables filters, citations and ACLs."""
    name = doc.metadata["file_name"]
    doc.metadata.update({
        "source": name,
        "groups": ACL.get(name, []),  # empty = nobody; never default to public
        "ingested_at": datetime.now(timezone.utc).isoformat(timespec="seconds"),
    })
    # keep bookkeeping out of the embedding text; the LLM still sees source for citations
    doc.excluded_embed_metadata_keys += ["groups", "ingested_at", "file_path", "file_size",
                                         "creation_date", "last_modified_date"]
    doc.excluded_llm_metadata_keys += ["groups", "ingested_at", "file_path", "file_size"]
    return doc


class ContextualHeader(TransformComponent):
    """Prepend 'document > section' to each chunk before embedding (cheap 'contextual retrieval').
    A chunk saying 'Up to 5 days may be carried over' embeds far better as
    'handbook.md > 1. Leave policy: Up to 5 days may be carried over'."""

    def __call__(self, nodes, **kwargs):
        for n in nodes:
            section = n.metadata.get("header_path", "").strip("/").replace("/", " > ")
            n.metadata["context"] = f"{n.metadata['source']} > {section}" if section else n.metadata["source"]
        return nodes


def build_pipeline() -> IngestionPipeline:
    store = QdrantVectorStore(client=qdrant_client.QdrantClient("localhost", port=6333), collection_name=COLLECTION)
    pipeline = IngestionPipeline(
        transformations=[
            MarkdownNodeParser(),                               # split on headings first ...
            SentenceSplitter(chunk_size=512, chunk_overlap=50),  # ... then cap long sections
            ContextualHeader(),
            OllamaEmbedding(model_name="nomic-embed-text"),
        ],
        vector_store=store,
        docstore=SimpleDocumentStore(),
        docstore_strategy=DocstoreStrategy.UPSERTS_AND_DELETE,
    )
    if STATE.exists():
        pipeline.load(str(STATE))  # restores the doc-hash docstore from the last run
    return pipeline


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--data", type=Path, default=DEFAULT_DATA)
    a = p.parse_args()

    docs = [add_metadata(d) for d in SimpleDirectoryReader(str(a.data), filename_as_id=True).load_data()]
    pipeline = build_pipeline()
    nodes = pipeline.run(documents=docs, show_progress=True)
    pipeline.persist(str(STATE))
    print(f"{len(docs)} documents seen, {len(nodes)} chunks (re)embedded. "
          f"0 on a re-run with no changes = incremental works.")

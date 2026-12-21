"""Query transformations and small-to-big retrieval.

Usage:  python query_transforms.py [hyde|multi|window|all]
  hyde    HyDE: generate a hypothetical answer, embed THAT, search with it
  multi   multi-query: LLM writes 3 rewrites, results fused with RRF
  window  sentence-window: match single sentences, send the LLM ±2 surrounding sentences
"""
import sys
from pathlib import Path

from llama_index.core import Settings, SimpleDirectoryReader, VectorStoreIndex
from llama_index.core.indices.query.query_transform import HyDEQueryTransform
from llama_index.core.node_parser import SentenceSplitter, SentenceWindowNodeParser
from llama_index.core.postprocessor import MetadataReplacementPostProcessor
from llama_index.core.query_engine import RetrieverQueryEngine, TransformQueryEngine
from llama_index.core.retrievers import QueryFusionRetriever
from llama_index.embeddings.ollama import OllamaEmbedding
from llama_index.llms.ollama import Ollama

DATA = Path(__file__).resolve().parents[2] / "data" / "sample"
Settings.llm = Ollama(model="llama3.2", request_timeout=120, temperature=0)
Settings.embed_model = OllamaEmbedding(model_name="nomic-embed-text")
QUESTION = "I'm moving to Lisbon for a month, can I keep working from there?"  # vague, conversational

docs = SimpleDirectoryReader(str(DATA)).load_data()


def show(title, resp):
    print(f"\n=== {title}\n{resp}\nsources: {[n.get_content()[:50] for n in resp.source_nodes]}")


def hyde():
    base = VectorStoreIndex.from_documents(docs).as_query_engine(similarity_top_k=3)
    # include_original=True embeds both the question and the fake answer
    engine = TransformQueryEngine(base, query_transform=HyDEQueryTransform(include_original=True))
    show("HyDE", engine.query(QUESTION))


def multi():
    retriever = QueryFusionRetriever(
        [VectorStoreIndex.from_documents(docs).as_retriever(similarity_top_k=5)],
        num_queries=4,  # original + 3 LLM rewrites
        mode="reciprocal_rerank", similarity_top_k=3, use_async=False, verbose=True,  # verbose prints the rewrites
    )
    show("multi-query", RetrieverQueryEngine.from_args(retriever).query(QUESTION))


def window():
    parser = SentenceWindowNodeParser.from_defaults(window_size=2, window_metadata_key="window",
                                                    original_text_metadata_key="original_text")
    index = VectorStoreIndex(parser.get_nodes_from_documents(docs))
    engine = index.as_query_engine(
        similarity_top_k=3,
        node_postprocessors=[MetadataReplacementPostProcessor(target_metadata_key="window")],  # small -> big
    )
    show("sentence window", engine.query(QUESTION))


def baseline():
    nodes = SentenceSplitter(chunk_size=512).get_nodes_from_documents(docs)
    show("baseline", VectorStoreIndex(nodes).as_query_engine(similarity_top_k=3).query(QUESTION))


if __name__ == "__main__":
    choice = sys.argv[1] if len(sys.argv) > 1 else "all"
    runs = {"hyde": [hyde], "multi": [multi], "window": [window], "all": [baseline, hyde, multi, window]}[choice]
    for fn in runs:
        fn()

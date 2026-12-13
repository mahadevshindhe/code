# Use Case: Knowledge Graph

## Business problem

Enterprise knowledge is spread across documents, wikis, tickets and code. Keyword search finds words, not meaning. A knowledge graph links **documents** to the **topics** they are about and the **entities** they mention, and links those concepts to each other (broader/narrower, related). Then you can find related content, navigate by concept, detect gaps, and ground LLM answers in connected facts (GraphRAG).

## Graph model

```mermaid
graph LR
    D((Document)) -- ABOUT --> T[Topic]
    D -- MENTIONS --> E[Entity]
    E -- RELATED_TO --> T
    T2[Topic] -- BROADER_THAN --> T
```

## Architecture

```mermaid
graph LR
    SRC[Confluence / SharePoint / Git] --> ETL[Ingestion pipeline]
    ETL -- "NER + topic classification<br/>(NLP or LLM)" --> ETL
    ETL -- "MERGE Document, Entity, Topic" --> N[(Neo4j)]
    ETL -- "embeddings" --> N
    SEARCH[Search / Q&A API<br/>Spring Boot] --> N
    SEARCH -- "vector index: semantic match<br/>+ graph expansion: context" --> LLM[LLM]
```

1. **Extraction:** entities and topics come from an NLP pipeline or an LLM, and are `MERGE`d on a normalised name, so "Neo4j" and "neo4j" become one node.
2. **Retrieval:** a full-text or vector index finds the entry points. Graph expansion adds related context. That is GraphRAG.
3. **Curation:** a taxonomy (`BROADER_THAN`) is maintained by people. Orphans and duplicates are surfaced by queries.

## Queries and expected output (verified)

| Query | Result |
|---|---|
| Q1 Related to doc-1 | doc-2 (relevance 3: Neo4j, Fraud Detection, Graph Databases), doc-3 (1: Neo4j) |
| Q2 Semantic search for "Databases" (incl. narrower topics and related entities) | doc-1, doc-2, doc-3 |
| Q3 Orphan documents | doc-4 "Quarterly Office Party Plan" |
| Q4 Entity co-occurrence | Cypher with Neo4j 1, Neo4j with Spring Data Neo4j 1 |

Q2 is where the graph clearly beats keyword search: doc-3 never says "Databases". It is found because it mentions *Neo4j*, which is RELATED_TO *Graph Databases*, which is narrower than *Databases*.

## Spring Boot implementation

`GET /api/use-cases/knowledge/documents/doc-1/related` (`UseCaseQueryService.relatedDocuments`):

```json
[ {"documentId":"doc-2","title":"Finding Fraud Rings with Cypher","sharedConcepts":["Fraud Detection","Neo4j","Graph Databases"],"relevance":3},
  {"documentId":"doc-3","title":"Spring Data Neo4j in Practice","sharedConcepts":["Neo4j"],"relevance":1} ]
```

## Enterprise considerations

- **Entity resolution** is the hardest part: decide the canonical keys, and keep aliases as `(:Alias)-[:REFERS_TO]->(:Entity)`.
- **Provenance:** store the source, extraction model and confidence on `MENTIONS`, so people can trust and audit the graph.
- **Vector + graph:** Neo4j 5 has native vector indexes (`CREATE VECTOR INDEX`), so embeddings and relationships live in one store. Spring AI has a Neo4j vector store.
- **Access control:** documents carry permissions. Filter by the user's groups inside the retrieval query (combine with the IAM use case).
- **Generic relationships hurt:** prefer specific types (`ABOUT`, `MENTIONS`, `AUTHORED_BY`) over `RELATED_TO {type}`.

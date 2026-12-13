package com.learning.neo4j.crm.usecases;

import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;

/**
 * Read-only queries for the enterprise use cases in /use-cases. Load each dataset first
 * (use-cases/&lt;name&gt;/dataset.cypher). The queries are identical to the ones in
 * use-cases/&lt;name&gt;/queries.cypher so documentation and code never drift.
 * <p>
 * Results are returned as maps on purpose: these are analytical projections, not entities.
 */
@Service
@Transactional(readOnly = true)
public class UseCaseQueryService {

    /** Fraud rings: account holders connected through shared devices, phones or bank accounts. */
    static final String FRAUD_RINGS = """
            MATCH (p:Person)-[:USES|HAS_PHONE|OWNS_ACCOUNT]->(shared)<-[:USES|HAS_PHONE|OWNS_ACCOUNT]-(other:Person)
            WHERE p.name < other.name
            WITH p, other, collect(DISTINCT labels(shared)[0] + ':' + coalesce(shared.id, shared.number)) AS sharedItems
            RETURN p.name AS person, other.name AS linkedTo, sharedItems, size(sharedItems) AS strength
            ORDER BY strength DESC, person, linkedTo
            """;

    /** IAM: effective permissions through nested groups and roles (authorization traversal). */
    static final String IAM_PERMISSIONS = """
            MATCH (u:User {id: $userId})-[:MEMBER_OF*0..5]->(holder)-[:HAS_ROLE]->(r:Role)-[:GRANTS]->(perm:Permission)-[:ON]->(res:Resource)
            RETURN DISTINCT perm.action AS action, res.name AS resource, r.name AS viaRole
            ORDER BY resource, action
            """;

    /** Dependency analysis: everything that breaks, directly or transitively, if a component fails. */
    static final String DEPENDENCY_IMPACT = """
            MATCH path = (impacted:Component)-[:DEPENDS_ON*1..6]->(:Component {name: $component})
            RETURN impacted.name AS component, [l IN labels(impacted) WHERE l <> 'Component'][0] AS type, min(length(path)) AS hops
            ORDER BY hops, component
            """;

    /** Knowledge graph: documents related through shared topics or mentioned entities. */
    static final String RELATED_DOCUMENTS = """
            MATCH (d:Document {id: $documentId})-[:ABOUT|MENTIONS]->(x)<-[:ABOUT|MENTIONS]-(other:Document)
            RETURN other.id AS documentId, other.title AS title, collect(DISTINCT x.name) AS sharedConcepts,
                   count(DISTINCT x) AS relevance
            ORDER BY relevance DESC, title
            """;

    /** Supply chain: finished goods and customers affected when a supplier fails. */
    static final String SUPPLIER_IMPACT = """
            MATCH (s:Supplier {id: $supplierId})-[:SUPPLIES]->(:Part)-[:USED_IN*1..5]->(fg:FinishedGood)
            OPTIONAL MATCH (fg)-[:SHIPPED_TO]->(w:Warehouse)
            RETURN fg.name AS finishedGood, collect(DISTINCT w.name) AS warehouses
            ORDER BY finishedGood
            """;

    private final Neo4jClient neo4jClient;

    public UseCaseQueryService(Neo4jClient neo4jClient) {
        this.neo4jClient = neo4jClient;
    }

    public Collection<Map<String, Object>> fraudRings() {
        return run(FRAUD_RINGS, Map.of());
    }

    public Collection<Map<String, Object>> permissions(String userId) {
        return run(IAM_PERMISSIONS, Map.of("userId", userId));
    }

    public Collection<Map<String, Object>> dependencyImpact(String component) {
        return run(DEPENDENCY_IMPACT, Map.of("component", component));
    }

    public Collection<Map<String, Object>> relatedDocuments(String documentId) {
        return run(RELATED_DOCUMENTS, Map.of("documentId", documentId));
    }

    public Collection<Map<String, Object>> supplierImpact(String supplierId) {
        return run(SUPPLIER_IMPACT, Map.of("supplierId", supplierId));
    }

    private Collection<Map<String, Object>> run(String cypher, Map<String, Object> params) {
        return neo4jClient.query(cypher).bindAll(params).fetch().all();
    }
}

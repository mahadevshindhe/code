package com.learning.neo4j.crm.service;

import com.learning.neo4j.crm.dto.CustomerDtos.CustomerResponse;
import com.learning.neo4j.crm.dto.CustomerDtos.NetworkMember;
import com.learning.neo4j.crm.dto.CustomerDtos.Recommendation;
import com.learning.neo4j.crm.exception.NotFoundException;
import com.learning.neo4j.crm.repository.CustomerRepository;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Graph traversals. Two styles are shown on purpose:
 * <ul>
 *   <li>Repository {@code @Query} methods when the result is a mapped entity (friends, common friends).</li>
 *   <li>{@link Neo4jClient} when the result is a projection/score that is not an entity
 *       (network distance, recommendations).</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class CustomerGraphService {

    static final int MAX_DEPTH = 4;

    /*
     * Variable-length bounds (*1..3) cannot be query parameters in Cypher, so the depth is
     * validated (1..MAX_DEPTH) and formatted in. Never format user strings into Cypher.
     */
    private static final String NETWORK_QUERY = """
            MATCH (c:Customer {id: $id})
            MATCH path = (c)-[:FRIEND_OF*1..%d]-(other:Customer)
            WHERE other <> c
            RETURN other.id AS id, other.name AS name, min(length(path)) AS distance
            ORDER BY distance, name
            """;

    /**
     * Collaborative filtering: "customers who bought what you bought also bought ...".
     * The peer hop and the recommendation hop are two MATCH clauses on purpose: inside ONE
     * pattern a relationship can be traversed only once, which would silently drop peers who
     * bought both products in the same order (the same PLACED relationship twice).
     */
    private static final String RECOMMENDATION_QUERY = """
            MATCH (c:Customer {id: $id})-[:PLACED]->(:Order)-[:CONTAINS]->(p:Product)
            WITH c, collect(DISTINCT p) AS bought
            UNWIND bought AS p
            MATCH (p)<-[:CONTAINS]-(:Order)<-[:PLACED]-(peer:Customer)
            WHERE peer <> c
            MATCH (peer)-[:PLACED]->(:Order)-[:CONTAINS]->(rec:Product)
            WHERE NOT rec IN bought
            RETURN rec.id AS productId, rec.name AS name, count(DISTINCT peer) AS score
            ORDER BY score DESC, name
            LIMIT $limit
            """;

    private final CustomerRepository customers;
    private final Neo4jClient neo4jClient;

    public CustomerGraphService(CustomerRepository customers, Neo4jClient neo4jClient) {
        this.customers = customers;
        this.neo4jClient = neo4jClient;
    }

    public List<CustomerResponse> friends(String id) {
        requireCustomer(id);
        return customers.findFriends(id).stream().map(CustomerResponse::from).toList();
    }

    public List<CustomerResponse> commonFriends(String id, String otherId) {
        requireCustomer(id);
        requireCustomer(otherId);
        return customers.findCommonFriends(id, otherId).stream().map(CustomerResponse::from).toList();
    }

    @Transactional
    public void addFriend(String id, String friendId) {
        if (id.equals(friendId)) {
            throw new IllegalArgumentException("A customer cannot befriend themselves");
        }
        if (customers.linkFriends(id, friendId) == 0) {
            throw new NotFoundException("Customer", customers.existsById(id) ? friendId : id);
        }
    }

    public List<NetworkMember> network(String id, int depth) {
        if (depth < 1 || depth > MAX_DEPTH) {
            throw new IllegalArgumentException("depth must be between 1 and " + MAX_DEPTH);
        }
        requireCustomer(id);
        return neo4jClient.query(NETWORK_QUERY.formatted(depth))
                .bindAll(Map.of("id", id))
                .fetchAs(NetworkMember.class)
                .mappedBy((types, row) -> new NetworkMember(
                        row.get("id").asString(), row.get("name").asString(), row.get("distance").asLong()))
                .all()
                .stream().toList();
    }

    public List<Recommendation> recommendations(String id, int limit) {
        requireCustomer(id);
        return neo4jClient.query(RECOMMENDATION_QUERY)
                .bindAll(Map.of("id", id, "limit", limit))
                .fetchAs(Recommendation.class)
                .mappedBy((types, row) -> new Recommendation(
                        row.get("productId").asString(), row.get("name").asString(), row.get("score").asLong()))
                .all()
                .stream().toList();
    }

    private void requireCustomer(String id) {
        if (!customers.existsById(id)) {
            throw new NotFoundException("Customer", id);
        }
    }
}

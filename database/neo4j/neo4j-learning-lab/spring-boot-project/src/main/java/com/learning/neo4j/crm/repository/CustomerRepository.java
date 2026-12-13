package com.learning.neo4j.crm.repository;

import com.learning.neo4j.crm.domain.Customer;
import org.springframework.data.neo4j.repository.Neo4jRepository;
import org.springframework.data.neo4j.repository.query.Query;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends Neo4jRepository<Customer, String> {

    /** Derived query: SDN generates MATCH (c:Customer) WHERE c.email = $email RETURN c ... */
    Optional<Customer> findByEmail(String email);

    /**
     * Custom Cypher returning mapped entities. To map the LIVES_AT relationship as well,
     * the query must return the root node plus collected relationships and related nodes.
     */
    @Query("""
            MATCH (:Customer {id: $id})-[:FRIEND_OF]-(f:Customer)
            OPTIONAL MATCH (f)-[r:LIVES_AT]->(a:Address)
            RETURN f, collect(r), collect(a)
            ORDER BY f.name
            """)
    List<Customer> findFriends(String id);

    @Query("""
            MATCH (:Customer {id: $id})-[:FRIEND_OF]-(f:Customer)-[:FRIEND_OF]-(:Customer {id: $otherId})
            WITH DISTINCT f
            OPTIONAL MATCH (f)-[r:LIVES_AT]->(a:Address)
            RETURN f, collect(r), collect(a)
            ORDER BY f.name
            """)
    List<Customer> findCommonFriends(String id, String otherId);

    /**
     * Undirected MERGE: creates the relationship once (in either direction) and is idempotent.
     * Returns 0 when either customer does not exist, because MATCH then produces no rows.
     */
    @Query("""
            MATCH (a:Customer {id: $id}), (b:Customer {id: $friendId})
            WHERE a <> b
            MERGE (a)-[:FRIEND_OF]-(b)
            RETURN count(*)
            """)
    long linkFriends(String id, String friendId);

    /** Deletes the customer and its address; orders are kept as business records. */
    @Query("""
            MATCH (c:Customer {id: $id})
            OPTIONAL MATCH (c)-[:LIVES_AT]->(a:Address)
            DETACH DELETE c, a
            """)
    void deleteWithAddress(String id);
}

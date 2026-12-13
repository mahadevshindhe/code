// Lab 06 — relationships and traversal on the CRM dataset.
// Prerequisite: scripts/02-seed-data.cypher is loaded.
//   Alice ─ Bob ─ Dave ─ Eve ─ Frank
//     └─ Carol ──┘

// 1. Direction. FRIEND_OF is stored with a direction (every relationship has one) but its meaning
//    is symmetric, so we query WITHOUT an arrow: -[:FRIEND_OF]-
MATCH (:Customer {id: 'c4'})-[:FRIEND_OF]->(f) RETURN 'outgoing' AS dir, collect(f.name) AS friends
UNION ALL
MATCH (:Customer {id: 'c4'})<-[:FRIEND_OF]-(f) RETURN 'incoming' AS dir, collect(f.name) AS friends
UNION ALL
MATCH (:Customer {id: 'c4'})-[:FRIEND_OF]-(f) RETURN 'either' AS dir, collect(f.name) AS friends;
// Expected: outgoing [Eve] | incoming [Bob, Carol] | either [Bob, Carol, Eve] (order may vary)

// 2. Friends of friends (2 hops), excluding direct friends and yourself
MATCH (me:Customer {id: 'c1'})-[:FRIEND_OF]-()-[:FRIEND_OF]-(fof:Customer)
WHERE fof <> me AND NOT (me)-[:FRIEND_OF]-(fof)
RETURN DISTINCT fof.name AS friendOfFriend;
// Expected: Dave

// 3. Variable-length traversal: everyone within 1..3 hops, with the shortest distance
//    (same query as CustomerGraphService.NETWORK_QUERY with depth = 3)
MATCH (c:Customer {id: 'c1'})
MATCH path = (c)-[:FRIEND_OF*1..3]-(other:Customer)
WHERE other <> c
RETURN other.id AS id, other.name AS name, min(length(path)) AS distance
ORDER BY distance, name;
// Expected: Bob 1, Carol 1, Dave 2, Eve 3

// 4. Shortest path between two customers
MATCH (a:Customer {id: 'c1'}), (b:Customer {id: 'c6'})
MATCH p = shortestPath((a)-[:FRIEND_OF*..10]-(b))
RETURN [n IN nodes(p) | n.name] AS route, length(p) AS hops;
// Expected: [Alice, Bob, Dave, Eve, Frank] or [Alice, Carol, Dave, Eve, Frank], hops 4

// 5. ALL shortest paths (there are two equally short routes Alice -> Dave)
MATCH (a:Customer {id: 'c1'}), (b:Customer {id: 'c4'})
MATCH p = allShortestPaths((a)-[:FRIEND_OF*..10]-(b))
RETURN [n IN nodes(p) | n.name] AS route;
// Expected: [Alice, Bob, Dave] and [Alice, Carol, Dave]

// 6. Neo4j 5 syntax for the same thing: SHORTEST k + quantified path pattern
MATCH p = SHORTEST 1 (:Customer {id: 'c1'})-[:FRIEND_OF]-{1,10}(:Customer {id: 'c6'})
RETURN [n IN nodes(p) | n.name] AS route;

// 7. Common friends (same as CustomerRepository.findCommonFriends)
MATCH (:Customer {id: 'c1'})-[:FRIEND_OF]-(f:Customer)-[:FRIEND_OF]-(:Customer {id: 'c4'})
RETURN DISTINCT f.name AS commonFriend ORDER BY commonFriend;
// Expected: Bob, Carol

// 8. Mixed relationship types: what did my friends buy?
MATCH (:Customer {id: 'c1'})-[:FRIEND_OF]-(f:Customer)-[:PLACED]->(:Order)-[:CONTAINS]->(p:Product)
RETURN p.name AS product, collect(DISTINCT f.name) AS boughtBy, count(DISTINCT f) AS friends
ORDER BY friends DESC, product;
// Expected: Clean Architecture [Bob, Carol] 2, Graph Databases [Bob, Carol] 2, Headphones [Bob] 1, Laptop [Bob] 1

// 9. Creating a relationship idempotently (same as CustomerRepository.linkFriends)
MATCH (a:Customer {id: 'c1'}), (b:Customer {id: 'c6'})
MERGE (a)-[:FRIEND_OF]-(b)
RETURN count(*) AS linked;

// ...and removing it again so the dataset stays as documented
MATCH (:Customer {id: 'c1'})-[r:FRIEND_OF]-(:Customer {id: 'c6'})
DELETE r;

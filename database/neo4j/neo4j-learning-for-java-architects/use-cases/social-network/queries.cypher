// Social network queries on the CRM dataset (scripts/02-seed-data.cypher).
//   Alice ─ Bob ─ Dave ─ Eve ─ Frank
//     └─ Carol ──┘

// Q1 — People you may know: friends of friends ranked by number of mutual friends
// Expected for Alice: Dave (2 mutual: Bob, Carol)
MATCH (me:Customer {id: 'c1'})-[:FRIEND_OF]-(friend)-[:FRIEND_OF]-(suggestion:Customer)
WHERE suggestion <> me AND NOT (me)-[:FRIEND_OF]-(suggestion)
RETURN suggestion.name AS suggestion, count(DISTINCT friend) AS mutualFriends,
       collect(DISTINCT friend.name) AS via
ORDER BY mutualFriends DESC, suggestion;

// Q2 — Degree centrality: most connected people (simple influence measure)
// Expected: Dave 3, then everyone else
MATCH (c:Customer)
RETURN c.name AS customer, COUNT { (c)-[:FRIEND_OF]-() } AS degree
ORDER BY degree DESC, customer;

// Q3 — Degrees of separation between two people
// Expected Alice -> Frank: 4
MATCH p = shortestPath((:Customer {id: 'c1'})-[:FRIEND_OF*..10]-(:Customer {id: 'c6'}))
RETURN length(p) AS degreesOfSeparation, [n IN nodes(p) | n.name] AS chain;

// Q4 — Triangles (closed friend groups): A-B, B-C, C-A
// Expected: none among Alice/Bob/Carol (Bob and Carol are not friends) => 0 rows
MATCH (a:Customer)-[:FRIEND_OF]-(b:Customer)-[:FRIEND_OF]-(c:Customer)-[:FRIEND_OF]-(a)
WHERE a.name < b.name AND b.name < c.name
RETURN a.name, b.name, c.name;

// Q5 — Bridges: people whose removal would disconnect the network.
// Eve is the only link to Frank; check who Frank can reach without Eve.
MATCH (frank:Customer {id: 'c6'})
OPTIONAL MATCH path = (frank)-[:FRIEND_OF*1..6]-(other:Customer)
WHERE NONE(n IN nodes(path) WHERE n.name = 'Eve')
RETURN count(DISTINCT other) AS reachableWithoutEve;
// Expected: 0  -> Eve is a bridge

// Q6 — Local community: everyone within 2 hops who lives in the same city
MATCH (me:Customer {id: 'c3'})-[:LIVES_AT]->(home:Address)
MATCH (me)-[:FRIEND_OF*1..2]-(other:Customer)-[:LIVES_AT]->(a:Address)
WHERE other <> me AND a.city = home.city
RETURN DISTINCT other.name AS neighbourInNetwork, a.city AS city;
// Expected for Carol (Paris): Eve (Carol-Dave-Eve)

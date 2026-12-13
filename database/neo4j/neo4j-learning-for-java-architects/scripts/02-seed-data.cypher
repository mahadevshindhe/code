// =====================================================================
// 02-seed-data.cypher — sample data for the Customer Relationship Graph Service
// Idempotent (MERGE on ids). Every lab, doc and Postman example uses this dataset.
//
//   Alice ─ Bob ─ Dave ─ Eve ─ Frank          (FRIEND_OF, undirected in meaning)
//     └─ Carol ──┘
//
// Note: version: 0 is required because Customer uses @Version (optimistic locking).
// A node without the version property would be treated as "new" by Spring Data Neo4j.
// =====================================================================

// ---- Categories -------------------------------------------------------
UNWIND [
  {id: 'cat-electronics', name: 'Electronics'},
  {id: 'cat-books',       name: 'Books'},
  {id: 'cat-sports',      name: 'Sports'}
] AS row
MERGE (c:Category {name: row.name})
SET c.id = row.id;

// ---- Products ---------------------------------------------------------
UNWIND [
  {id: 'p1', sku: 'SKU-LAPTOP',   name: 'Laptop',             price: 1200.0, category: 'Electronics'},
  {id: 'p2', sku: 'SKU-HEADPH',   name: 'Headphones',         price: 150.0,  category: 'Electronics'},
  {id: 'p3', sku: 'SKU-GRAPHDB',  name: 'Graph Databases',    price: 45.0,   category: 'Books'},
  {id: 'p4', sku: 'SKU-CLEANARC', name: 'Clean Architecture', price: 40.0,   category: 'Books'},
  {id: 'p5', sku: 'SKU-SHOES',    name: 'Running Shoes',      price: 90.0,   category: 'Sports'},
  {id: 'p6', sku: 'SKU-YOGA',     name: 'Yoga Mat',           price: 30.0,   category: 'Sports'}
] AS row
MERGE (p:Product {id: row.id})
SET p.sku = row.sku, p.name = row.name, p.price = row.price
WITH p, row
MATCH (c:Category {name: row.category})
MERGE (p)-[:BELONGS_TO]->(c);

// ---- Customers and addresses -----------------------------------------
UNWIND [
  {id: 'c1', name: 'Alice', email: 'alice@example.com', street: '1 Baker St',      city: 'London', country: 'UK'},
  {id: 'c2', name: 'Bob',   email: 'bob@example.com',   street: '22 Oxford Rd',    city: 'London', country: 'UK'},
  {id: 'c3', name: 'Carol', email: 'carol@example.com', street: '5 Rue de Rivoli', city: 'Paris',  country: 'FR'},
  {id: 'c4', name: 'Dave',  email: 'dave@example.com',  street: '9 Unter den Linden', city: 'Berlin', country: 'DE'},
  {id: 'c5', name: 'Eve',   email: 'eve@example.com',   street: '3 Rue Cler',      city: 'Paris',  country: 'FR'},
  {id: 'c6', name: 'Frank', email: 'frank@example.com', street: '7 Gran Via',      city: 'Madrid', country: 'ES'}
] AS row
MERGE (c:Customer {id: row.id})
SET c.name = row.name, c.email = row.email, c.version = coalesce(c.version, 0)
MERGE (a:Address {id: 'addr-' + row.id})
SET a.street = row.street, a.city = row.city, a.country = row.country
MERGE (c)-[:LIVES_AT]->(a);

// ---- Friendships (stored once, queried without direction) -------------
UNWIND [['c1','c2'], ['c1','c3'], ['c2','c4'], ['c3','c4'], ['c4','c5'], ['c5','c6']] AS pair
MATCH (a:Customer {id: pair[0]}), (b:Customer {id: pair[1]})
MERGE (a)-[:FRIEND_OF]->(b);

// ---- Orders -----------------------------------------------------------
UNWIND [
  {id: 'o1', customer: 'c1', at: '2026-01-10T10:00:00Z', lines: [{p: 'p1', q: 1}, {p: 'p3', q: 1}]},
  {id: 'o2', customer: 'c2', at: '2026-01-11T09:30:00Z', lines: [{p: 'p1', q: 1}, {p: 'p2', q: 1}]},
  {id: 'o3', customer: 'c3', at: '2026-01-12T14:15:00Z', lines: [{p: 'p3', q: 1}, {p: 'p4', q: 2}]},
  {id: 'o4', customer: 'c4', at: '2026-01-13T18:45:00Z', lines: [{p: 'p2', q: 1}, {p: 'p5', q: 1}]},
  {id: 'o5', customer: 'c5', at: '2026-01-14T08:00:00Z', lines: [{p: 'p5', q: 1}, {p: 'p6', q: 1}]},
  {id: 'o6', customer: 'c2', at: '2026-01-15T20:10:00Z', lines: [{p: 'p3', q: 1}, {p: 'p4', q: 1}]}
] AS row
MATCH (c:Customer {id: row.customer})
MERGE (o:Order {id: row.id})
SET o.orderedAt = datetime(row.at)
MERGE (c)-[:PLACED]->(o)
WITH o, row
UNWIND row.lines AS line
MATCH (p:Product {id: line.p})
MERGE (o)-[r:CONTAINS]->(p)
SET r.quantity = line.q;

// ---- Verify -----------------------------------------------------------
MATCH (n) RETURN labels(n)[0] AS label, count(*) AS nodes ORDER BY label;

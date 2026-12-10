// 04 - INDEXES: single, compound (ESR), multikey, unique, partial, sparse, TTL, text, wildcard,
//               hashed, 2dsphere, hidden, covered queries, explain
use("shop");

// Single-field & compound. ESR rule: Equality fields, then Sort fields, then Range fields.
db.orders.createIndex({ customerId: 1 });
db.orders.createIndex({ status: 1, orderDate: -1, total: 1 }, { name: "status_date_total" });

// Uses status_date_total: equality(status) -> sort(orderDate) -> range(total)
db.orders.find({ status: "delivered", total: { $gt: 100 } }).sort({ orderDate: -1 });

// Multikey (index on an array field — one entry per element)
db.orders.createIndex({ "items.sku": 1 });

// Unique (+ collation-aware case-insensitive uniqueness)
db.customers.createIndex({ email: 1 }, { unique: true });

// Partial: only index docs matching a filter (smaller, cheaper)
db.orders.createIndex({ orderDate: 1 }, { partialFilterExpression: { status: "pending" }, name: "pending_by_date" });

// Sparse: skip docs missing the field
db.products.createIndex({ sizes: 1 }, { sparse: true });

// TTL: Mongo deletes docs ~60s after expireAfterSeconds passes (background monitor runs every 60s)
db.sessions.drop();
db.sessions.createIndex({ createdAt: 1 }, { expireAfterSeconds: 3600 });
db.sessions.insertOne({ user: 1, createdAt: new Date() });

// Text index (one per collection) with weights
db.products.createIndex({ name: "text", description: "text" }, { weights: { name: 10, description: 1 }, name: "product_text" });

// Wildcard: index arbitrary/unknown keys under a path (e.g. user-defined attributes)
db.products.createIndex({ "specs.$**": 1 });
db.products.find({ "specs.ram": 16 });

// Hashed: used for hashed shard keys / even distribution; equality only
db.customers.createIndex({ city: "hashed" });

// Geospatial
db.stores.createIndex({ location: "2dsphere" });

// Hidden index: keep it maintained but invisible to the planner — safe way to test dropping an index
db.orders.hideIndex("customerId_1");
db.orders.unhideIndex("customerId_1");

// ---------- Covered query: all filter + projected fields in the index, _id excluded ----------
db.orders.find({ status: "delivered" }, { _id: 0, status: 1, orderDate: 1, total: 1 })
  .explain("executionStats").executionStats.totalDocsExamined;   // 0 => covered

// ---------- Explain ----------
const exp = db.orders.find({ customerId: 1 }).explain("executionStats");
printjson({
  winningStage: exp.queryPlanner.winningPlan.inputStage?.stage ?? exp.queryPlanner.winningPlan.stage, // IXSCAN good, COLLSCAN bad
  nReturned: exp.executionStats.nReturned,
  keysExamined: exp.executionStats.totalKeysExamined,
  docsExamined: exp.executionStats.totalDocsExamined      // ideal: keys ≈ docs ≈ nReturned
});

// Force / compare a plan
db.orders.find({ customerId: 1 }).hint({ customerId: 1 });
db.orders.find({ customerId: 1 }).hint({ $natural: 1 });  // force collection scan

// ---------- Management ----------
db.orders.getIndexes();
db.orders.aggregate([{ $indexStats: {} }]);                // usage counters — find unused indexes
db.orders.dropIndex("pending_by_date");

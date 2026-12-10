// 14 - PERFORMANCE TUNING: profiler, explain on aggregation, slow query diagnosis, pagination
use("shop");

// ---------- Profiler: log slow operations into db.system.profile ----------
db.setProfilingLevel(1, { slowms: 0 });          // 0=off 1=slow only 2=all  (slowms 0 just for the demo)
db.orders.find({ total: { $gt: 1000 } }).toArray();
db.orders.find({ status: "shipped" }).sort({ total: -1 }).toArray();
db.system.profile.find({ ns: "shop.orders" }, { op: 1, command: 1, millis: 1, planSummary: 1, docsExamined: 1, keysExamined: 1 })
  .sort({ ts: -1 }).limit(3);
db.setProfilingLevel(0, { slowms: 100 });

// ---------- Explain an aggregation ----------
db.orders.explain("executionStats").aggregate([
  { $match: { status: "delivered" } },
  { $group: { _id: "$customerId", total: { $sum: "$total" } } }
]);

// ---------- Diagnose: COLLSCAN -> add index -> IXSCAN ----------
const before = db.orders.find({ total: { $gt: 1000 } }).explain("executionStats");
print("before: " + before.queryPlanner.winningPlan.stage + " docsExamined=" + before.executionStats.totalDocsExamined);
db.orders.createIndex({ total: 1 });
const after = db.orders.find({ total: { $gt: 1000 } }).explain("executionStats");
print("after:  " + (after.queryPlanner.winningPlan.inputStage?.stage) + " docsExamined=" + after.executionStats.totalDocsExamined);

// Sort without an index = in-memory SORT stage (100MB limit). Look for "SORT" in the plan.
db.orders.find({ status: "shipped" }).sort({ total: -1 }).explain().queryPlanner.winningPlan;

// ---------- Pagination: keyset (range) beats skip() at depth ----------
db.orders.find().sort({ _id: 1 }).skip(3).limit(3);               // skip walks & discards N docs
const lastSeenId = 1003;
db.orders.find({ _id: { $gt: lastSeenId } }).sort({ _id: 1 }).limit(3);   // O(page) using the _id index

// ---------- Query plan cache ----------
db.orders.getPlanCache().list();
db.orders.getPlanCache().clear();

// ---------- Projection reduces network + memory ----------
db.orders.find({ customerId: 1 }, { _id: 1, total: 1 });

// ---------- Indexes in RAM? working set check ----------
db.orders.totalIndexSize();
db.serverStatus().wiredTiger.cache["maximum bytes configured"];

// ---------- Query settings / slow-query guardrails ----------
db.orders.find({ status: "pending" }).maxTimeMS(2000);             // abort runaway queries
db.orders.dropIndex({ total: 1 });

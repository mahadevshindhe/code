// 09 - CHANGE STREAMS (requires replica set / sharded cluster)
// Real-time feed of inserts/updates/deletes built on the oplog. Use for CDC, cache invalidation,
// event-driven microservices, outbox relays. Resume tokens make consumers crash-safe.
use("shop");

const watchCursor = db.orders.watch(
  [{ $match: { operationType: { $in: ["insert", "update"] }, "fullDocument.total": { $gte: 100 } } }],
  { fullDocument: "updateLookup" }        // include the current full doc on updates
);

// Generate events
db.orders.insertOne({ _id: 2001, customerId: 2, status: "pending", total: 250, orderDate: new Date(), items: [] });
db.orders.updateOne({ _id: 2001 }, { $set: { status: "shipped" } });
db.orders.insertOne({ _id: 2002, customerId: 2, status: "pending", total: 5, orderDate: new Date(), items: [] }); // filtered out

let resumeToken;
for (let i = 0; i < 2; i++) {
  const ev = watchCursor.tryNext() ?? (sleep(500), watchCursor.tryNext());
  if (!ev) break;
  resumeToken = ev._id;                   // persist this to resume after a crash
  printjson({ op: ev.operationType, id: ev.documentKey._id, status: ev.fullDocument?.status });
}
watchCursor.close();

// Resume from a stored token (no events missed while within the oplog window)
const resumed = db.orders.watch([], { resumeAfter: resumeToken });
resumed.close();

// Watch a whole database or the whole deployment
const dbStream = db.watch();                  dbStream.close();
const clusterStream = db.getMongo().watch();  clusterStream.close();

// Pre/post images (6.0+) — get the document as it was BEFORE an update/delete
db.runCommand({ collMod: "orders", changeStreamPreAndPostImages: { enabled: true } });
const pre = db.orders.watch([], { fullDocumentBeforeChange: "whenAvailable" });
db.orders.deleteOne({ _id: 2001 });
sleep(500);
const delEvent = pre.tryNext();
printjson({ op: delEvent?.operationType, before: delEvent?.fullDocumentBeforeChange });
pre.close();

db.orders.deleteMany({ _id: { $in: [2001, 2002] } });
db.runCommand({ collMod: "orders", changeStreamPreAndPostImages: { enabled: false } });

// 08 - TRANSACTIONS, READ/WRITE CONCERNS, READ PREFERENCE, CAUSAL CONSISTENCY
// Multi-document transactions require a replica set (docker-compose starts rs0).
use("bank");
db.accounts.drop();
db.ledger.drop();
db.accounts.insertMany([{ _id: "A", balance: 500 }, { _id: "B", balance: 100 }]);
db.createCollection("ledger"); // create collections before the txn (implicit create inside txn is allowed in 4.4+ but slower)

function transfer(from, to, amount) {
  const session = db.getMongo().startSession();
  const accounts = session.getDatabase("bank").accounts;
  const ledger = session.getDatabase("bank").ledger;
  session.startTransaction({ readConcern: { level: "snapshot" }, writeConcern: { w: "majority" } });
  try {
    const res = accounts.updateOne({ _id: from, balance: { $gte: amount } }, { $inc: { balance: -amount } });
    if (res.modifiedCount !== 1) throw new Error("Insufficient funds in " + from);
    accounts.updateOne({ _id: to }, { $inc: { balance: amount } });
    ledger.insertOne({ from, to, amount, at: new Date() });
    session.commitTransaction();
    print(`Transferred ${amount} ${from} -> ${to}`);
  } catch (e) {
    session.abortTransaction();         // all-or-nothing rollback
    print("Aborted: " + e.message);
  } finally {
    session.endSession();
  }
}

transfer("A", "B", 200);   // commits
transfer("B", "A", 9999);  // aborts, nothing changes
db.accounts.find();
db.ledger.find();

// ---------- Write concern: how many nodes must acknowledge ----------
db.accounts.insertOne({ _id: "C", balance: 0 }, { writeConcern: { w: "majority", j: true, wtimeout: 5000 } });
db.accounts.insertOne({ _id: "D", balance: 0 }, { writeConcern: { w: 1 } });   // primary only (faster, can roll back)

// ---------- Read concern: what data a read can see ----------
db.accounts.find().readConcern("local");      // default: latest on this node, may roll back
db.accounts.find().readConcern("majority");   // only majority-committed data, durable
db.runCommand({ find: "accounts", readConcern: { level: "linearizable" }, filter: { _id: "A" } }); // strongest, primary only

// ---------- Read preference: which member serves reads ----------
db.getMongo().setReadPref("primaryPreferred");
db.accounts.find().readPref("secondaryPreferred");   // offload reads (can be stale)
db.accounts.find().readPref("nearest", [{ region: "ap-south-1" }]); // tag sets for geo-local reads (no matching tags locally => falls back)
db.getMongo().setReadPref("primary");

// ---------- Causal consistency: read-your-own-writes across secondaries ----------
const s = db.getMongo().startSession({ causalConsistency: true });
const acc = s.getDatabase("bank").accounts;
acc.updateOne({ _id: "A" }, { $inc: { balance: 1 } }, { writeConcern: { w: "majority" } });
acc.find({ _id: "A" }).readConcern("majority").readPref("secondaryPreferred").toArray(); // sees the write
s.endSession();

// Single-document writes are ALWAYS atomic — prefer modeling so a business op touches one doc.

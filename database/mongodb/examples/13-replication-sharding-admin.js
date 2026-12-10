// 13 - REPLICATION, SHARDING & ADMIN COMMANDS
use("admin");

// ---------- Replica set ----------
rs.status().members.map(m => ({ name: m.name, state: m.stateStr, health: m.health }));
rs.conf();                                   // members, priorities, votes, tags
db.hello();                                  // isWritablePrimary, setName, hosts
rs.printReplicationInfo();                   // oplog size & time window (= how long a secondary can be down)
rs.printSecondaryReplicationInfo();          // replication lag per secondary
db.getSiblingDB("local").oplog.rs.find().sort({ $natural: -1 }).limit(3);  // raw oplog entries

// Typical production changes (need a 3+ node set; shown for reference):
// rs.add({ host: "mongo2:27017", priority: 1 });
// rs.add({ host: "mongo3:27017", priority: 0, hidden: true, votes: 0 });   // hidden node for backups/analytics
// rs.addArb("arb:27017");                                                 // arbiter: votes, no data (avoid if possible)
// cfg = rs.conf(); cfg.members[1].priority = 2; rs.reconfig(cfg);         // prefer node as primary
// rs.stepDown(60);                                                         // force election (maintenance)
// cfg.members[2].secondaryDelaySecs = 3600; cfg.members[2].priority = 0;   // delayed member = "undo" for bad deletes

// ---------- Sharding (requires mongos + config servers; reference only) ----------
// sh.enableSharding("shop");                                       // implicit in 6.0+
// sh.shardCollection("shop.orders", { customerId: "hashed" });     // even writes, scatter-gather for ranges
// sh.shardCollection("shop.events", { tenantId: 1, ts: 1 });       // ranged compound: targeted + ordered
// sh.reshardCollection("shop.orders", { region: 1, customerId: 1 }); // change shard key online (5.0+)
// sh.addShardToZone("shard-eu", "EU"); sh.updateZoneKeyRange("shop.users", { region: "EU" }, { region: "EU~" }, "EU"); // data residency
// sh.status(); db.orders.getShardDistribution(); sh.balancerCollectionStatus("shop.orders");

// ---------- Server / DB / collection stats ----------
const st = db.serverStatus();
printjson({ version: st.version, uptimeSec: st.uptime, connections: st.connections,
            opcounters: st.opcounters, cacheBytes: st.wiredTiger?.cache?.["bytes currently in the cache"] });
db.getSiblingDB("shop").stats({ scale: 1024 });               // KB
db.getSiblingDB("shop").orders.stats().storageSize;
db.getSiblingDB("shop").runCommand({ collStats: "orders" }).totalIndexSize;
db.adminCommand({ listDatabases: 1, nameOnly: true });
db.adminCommand({ getParameter: 1, featureCompatibilityVersion: 1 });

// ---------- Running operations ----------
db.currentOp({ active: true, secs_running: { $gt: 5 } });   // long-running ops
// db.killOp(<opid>);

// ---------- Collection admin ----------
use("shop");
db.tmp_rename.drop(); db.tmp_rename2.drop();
db.tmp_rename.insertOne({ x: 1 });
db.tmp_rename.renameCollection("tmp_rename2");
db.runCommand({ compact: "tmp_rename2", force: true });      // reclaim disk (blocks less in 4.4+)
db.tmp_rename2.validate({ full: false }).valid;
db.tmp_rename2.drop();

// Backup/restore are CLI tools (run in a terminal, not the shell):
//   mongodump --uri "mongodb://localhost:27017" --db shop --out ./dump
//   mongorestore --uri "mongodb://localhost:27017" ./dump
//   mongoexport --db shop --collection orders --out orders.json ; mongoimport ...
// Production: Atlas continuous backup / PITR, or filesystem snapshots + oplog.

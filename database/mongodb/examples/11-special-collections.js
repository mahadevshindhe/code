// 11 - SPECIAL COLLECTIONS: time series, capped, views, on-demand materialized views, clustered
use("iot");
db.dropDatabase();

// ---------- Time series collection (5.0+): columnar bucketing, compression, auto-expiry ----------
db.createCollection("metrics", {
  timeseries: { timeField: "ts", metaField: "meta", granularity: "minutes" },
  expireAfterSeconds: 60 * 60 * 24 * 30                    // keep 30 days
});
const base = ISODate("2024-09-01T10:00:00Z").getTime();
db.metrics.insertMany(Array.from({ length: 60 }, (_, i) => ({
  ts: new Date(base + i * 60000),
  meta: { sensorId: i % 2 ? "s1" : "s2", site: "blr" },
  temp: 20 + (i % 10) * 0.5
})));
// 15-minute averages per sensor
db.metrics.aggregate([
  { $group: { _id: { sensor: "$meta.sensorId", bucket: { $dateTrunc: { date: "$ts", unit: "minute", binSize: 15 } } },
              avgTemp: { $avg: "$temp" }, maxTemp: { $max: "$temp" } } },
  { $sort: { "_id.sensor": 1, "_id.bucket": 1 } }
]);
// Moving average with window functions
db.metrics.aggregate([
  { $match: { "meta.sensorId": "s1" } },
  { $setWindowFields: { sortBy: { ts: 1 }, output: {
      movingAvg: { $avg: "$temp", window: { range: [-5, 0], unit: "minute" } } } } },
  { $limit: 5 }
]);

// ---------- Capped collection: fixed size, insertion order, oldest auto-overwritten (logs/queues) ----------
db.createCollection("app_log", { capped: true, size: 1024 * 1024, max: 5 });
for (let i = 1; i <= 8; i++) db.app_log.insertOne({ i, msg: "event " + i });
db.app_log.find();                              // only the last 5 remain
db.app_log.find().sort({ $natural: -1 });       // newest first
// Tailable cursor (like `tail -f`): db.app_log.find().tailable()

// ---------- Standard view: read-only, computed at query time ----------
db.createView("hourly_temps", "metrics", [
  { $group: { _id: { $dateTrunc: { date: "$ts", unit: "hour" } }, avg: { $avg: "$temp" } } }
]);
db.hourly_temps.find();

// View for column-level security: expose only safe fields
use("shop");
db.customers_public.drop();
db.createView("customers_public", "customers", [{ $project: { name: 1, city: 1, tier: 1 } }]);
db.customers_public.find();

// ---------- On-demand materialized view: $merge refreshes a real (indexable) collection ----------
db.orders.aggregate([
  { $group: { _id: "$status", count: { $sum: 1 }, revenue: { $sum: "$total" } } },
  { $merge: { into: "order_status_mv", whenMatched: "replace", whenNotMatched: "insert" } }
]);
db.order_status_mv.find();

// ---------- Clustered collection (5.3+): docs stored in _id order; great for range scans on _id ----------
use("iot");
db.createCollection("events", { clusteredIndex: { key: { _id: 1 }, unique: true } });
db.events.insertOne({ _id: new Date(), type: "boot" });

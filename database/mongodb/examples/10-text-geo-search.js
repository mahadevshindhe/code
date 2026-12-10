// 10 - TEXT SEARCH & GEOSPATIAL QUERIES
// (Atlas Search / Vector Search use $search / $vectorSearch — Atlas-only, see notes.)
use("shop");

// ---------- Text search (needs a text index; 04-indexes.js creates product_text) ----------
db.products.createIndex({ name: "text", description: "text" }, { weights: { name: 10, description: 1 }, name: "product_text" });

db.products.find({ $text: { $search: "laptop battery" } },           // OR of terms
                 { score: { $meta: "textScore" }, name: 1 })
  .sort({ score: { $meta: "textScore" } });
db.products.find({ $text: { $search: "\"noise cancelling\"" } });    // exact phrase
db.products.find({ $text: { $search: "shoes -yoga" } });             // exclude term
db.products.aggregate([
  { $match: { $text: { $search: "coffee mouse" } } },
  { $project: { name: 1, score: { $meta: "textScore" } } }
]);

// ---------- Geospatial (2dsphere; coordinates are [longitude, latitude]) ----------
db.stores.createIndex({ location: "2dsphere" });
const me = { type: "Point", coordinates: [77.6100, 12.9700] };      // near MG Road, Bengaluru

// Nearest stores within 5 km (sorted by distance)
db.stores.find({ location: { $near: { $geometry: me, $maxDistance: 5000 } } });

// Within a radius (unsorted) — radius in radians = km / 6378.1
db.stores.find({ location: { $geoWithin: { $centerSphere: [me.coordinates, 10 / 6378.1] } } });

// Within a polygon
db.stores.find({ location: { $geoWithin: { $geometry: { type: "Polygon", coordinates: [[
  [77.58, 12.92], [77.66, 12.92], [77.66, 12.99], [77.58, 12.99], [77.58, 12.92] ]] } } } });

// Distance in metres via $geoNear (must be first stage)
db.stores.aggregate([
  { $geoNear: { near: me, distanceField: "distMeters", spherical: true } },
  { $project: { name: 1, km: { $round: [{ $divide: ["$distMeters", 1000] }, 2] } } }
]);

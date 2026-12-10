// 07 - DATA MODELING PATTERNS
// Embedding vs referencing, one-to-few/many/squillions, extended reference, subset, computed,
// bucket, outlier, attribute, polymorphic, schema versioning, tree patterns
use("modeling");
db.dropDatabase();

// 1) EMBED (one-to-few, read together, bounded): addresses inside user
db.users.insertOne({ _id: 1, name: "Asha",
  addresses: [{ type: "home", city: "Bengaluru" }, { type: "work", city: "Bengaluru" }] });

// 2) REFERENCE (one-to-many, unbounded or shared): comments point to post
db.posts.insertOne({ _id: 10, title: "Hello MongoDB" });
db.comments.insertMany([{ postId: 10, text: "Nice!" }, { postId: 10, text: "Thanks" }]);
db.comments.createIndex({ postId: 1 });
db.posts.aggregate([{ $lookup: { from: "comments", localField: "_id", foreignField: "postId", as: "comments" } }]);

// 3) EXTENDED REFERENCE: copy the few fields you always need to avoid a $lookup
db.orders.insertOne({ _id: 1, customer: { id: 1, name: "Asha", city: "Bengaluru" }, total: 99 });
// trade-off: must update copies if name changes (acceptable when it rarely changes)

// 4) SUBSET: keep latest N reviews embedded, full history in its own collection
db.products.insertOne({ _id: "P1", name: "Laptop", recentReviews: [] });
for (let i = 1; i <= 15; i++) {
  db.reviews.insertOne({ productId: "P1", n: i, text: "review " + i });
  db.products.updateOne({ _id: "P1" },
    { $push: { recentReviews: { $each: [{ n: i, text: "review " + i }], $slice: -10 } } });  // keep last 10
}

// 5) COMPUTED: maintain aggregates on write instead of computing on every read
db.products.updateOne({ _id: "P1" }, { $inc: { reviewCount: 1, ratingSum: 5 } });

// 6) BUCKET: group time-series readings into one doc per sensor per hour (fewer docs, smaller indexes)
db.sensor_buckets.updateOne(
  { sensorId: "s1", hour: ISODate("2024-09-01T10:00:00Z"), count: { $lt: 200 } },
  { $push: { readings: { t: ISODate("2024-09-01T10:05:00Z"), v: 21.4 } }, $inc: { count: 1, sum: 21.4 } },
  { upsert: true }
);

// 7) OUTLIER: flag the rare huge doc and overflow to another collection
db.books.insertOne({ _id: "b1", title: "Best seller", buyers: [/* first 1000 ids */], hasOverflow: true });
db.book_buyers_overflow.insertOne({ bookId: "b1", page: 2, buyers: [/* next 1000 */] });

// 8) ATTRIBUTE: many sparse, similar fields -> array of k/v so one index covers them
db.items.insertOne({ name: "Movie", releases: [
  { k: "release_US", v: ISODate("2024-05-01") }, { k: "release_IN", v: ISODate("2024-05-10") } ] });
db.items.createIndex({ "releases.k": 1, "releases.v": 1 });
db.items.find({ releases: { $elemMatch: { k: "release_IN", v: { $gte: ISODate("2024-05-01") } } } });

// 9) POLYMORPHIC: different shapes in one collection, discriminated by a type field
db.vehicles.insertMany([
  { type: "car",   wheels: 4, doors: 4 },
  { type: "bike",  wheels: 2, hasBell: true },
  { type: "truck", wheels: 6, payloadTons: 10 }
]);
db.vehicles.find({ type: "bike" });

// 10) SCHEMA VERSIONING: migrate lazily; app handles both versions
db.contacts.insertMany([
  { name: "Old", phone: "123" },                                                    // v1 (no version)
  { name: "New", schemaVersion: 2, phones: [{ type: "mobile", number: "456" }] }   // v2
]);
db.contacts.updateMany({ schemaVersion: { $exists: false } }, [
  { $set: { schemaVersion: 2, phones: [{ type: "unknown", number: "$phone" }] } }, { $unset: "phone" }
]);

// 11) TREES: parent reference, child references, array of ancestors, materialized path
db.categories.insertMany([
  { _id: "Electronics", parent: null,          ancestors: [],                         path: ",Electronics," },
  { _id: "Computers",   parent: "Electronics", ancestors: ["Electronics"],            path: ",Electronics,Computers," },
  { _id: "Laptops",     parent: "Computers",   ancestors: ["Electronics", "Computers"], path: ",Electronics,Computers,Laptops," }
]);
db.categories.find({ ancestors: "Electronics" });         // all descendants (array of ancestors)
db.categories.find({ path: /,Computers,/ });              // subtree (materialized path)

// 12) MANY-TO-MANY: arrays of references on one/both sides
db.students.insertOne({ _id: "s1", name: "Ravi", courseIds: ["c1", "c2"] });
db.courses.insertMany([{ _id: "c1", title: "DBs" }, { _id: "c2", title: "Networks" }]);
db.students.aggregate([{ $lookup: { from: "courses", localField: "courseIds", foreignField: "_id", as: "courses" } }]);

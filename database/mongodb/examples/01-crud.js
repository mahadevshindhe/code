// 01 - CRUD: insert, find, update, replace, delete, upsert, bulkWrite, findOneAndUpdate
use("shop");

// ---------- CREATE ----------
db.customers.insertOne({ _id: 99, name: "Test User", email: "test@example.com", age: 20, tier: "bronze" });
try {
  db.customers.insertMany(
    [{ _id: 100, name: "Bulk A" }, { _id: 100, name: "Dup" }, { _id: 101, name: "Bulk B" }],
    { ordered: false } // unordered: still inserts 101 after the duplicate-key error on _id 100
  );
} catch (e) { print("Expected duplicate key error: " + e.code); }

// ---------- READ ----------
db.customers.find();                                            // all docs
db.customers.findOne({ _id: 1 });                               // one doc
db.customers.find({ tier: "gold" }, { name: 1, email: 1, _id: 0 }); // projection
db.customers.find({ "address.country": "IN" });                 // dot notation into embedded doc
db.customers.find().sort({ age: -1 }).skip(1).limit(2);         // sort / paginate
db.customers.countDocuments({ tier: "gold" });
db.customers.estimatedDocumentCount();                          // metadata-based, fast
db.products.distinct("category");

// ---------- UPDATE ----------
db.customers.updateOne({ _id: 99 }, { $set: { age: 21 }, $currentDate: { updatedAt: true } });
db.customers.updateMany({ tier: "bronze" }, { $inc: { loyaltyPoints: 10 } });
db.customers.replaceOne({ _id: 99 }, { name: "Test User", email: "new@example.com", tier: "silver" }); // whole doc replaced

// Upsert: insert if no match
db.customers.updateOne(
  { email: "upsert@example.com" },
  { $set: { name: "Upsert User" }, $setOnInsert: { _id: 102, createdAt: new Date() } },
  { upsert: true }
);

// Atomic read-modify-write; returns the updated doc
db.products.findOneAndUpdate(
  { _id: "P101", stock: { $gte: 1 } },
  { $inc: { stock: -1 } },
  { returnDocument: "after", projection: { name: 1, stock: 1 } }
);

// ---------- DELETE ----------
db.customers.deleteOne({ _id: 99 });
db.customers.deleteMany({ _id: { $in: [100, 101, 102] } });
db.customers.findOneAndDelete({ email: "nobody@example.com" }); // null when nothing matches

// ---------- BULK WRITE ----------
db.products.bulkWrite([
  { insertOne: { document: { _id: "P900", name: "Temp", price: 1 } } },
  { updateOne: { filter: { _id: "P900" }, update: { $set: { price: 2 } } } },
  { deleteOne: { filter: { _id: "P900" } } }
], { ordered: true });

// Restore stock changed above
db.products.updateOne({ _id: "P101" }, { $inc: { stock: 1 } });

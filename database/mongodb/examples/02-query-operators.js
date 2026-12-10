// 02 - QUERY OPERATORS: comparison, logical, element, evaluation, array, projection
use("shop");

// ---------- Comparison ----------
db.products.find({ price: { $gt: 100 } });
db.products.find({ price: { $gte: 30, $lte: 120 } });
db.products.find({ category: { $in: ["sports", "home"] } });
db.products.find({ category: { $nin: ["electronics"] } });
db.orders.find({ status: { $ne: "cancelled" } });

// ---------- Logical ----------
db.customers.find({ $and: [{ tier: "gold" }, { age: { $lt: 35 } }] });   // same as { tier:"gold", age:{$lt:35} }
db.customers.find({ $or: [{ city: "London" }, { tier: "gold" }] });
db.customers.find({ age: { $not: { $gt: 40 } } });                       // also matches docs without age
db.customers.find({ $nor: [{ tier: "gold" }, { tier: "silver" }] });

// ---------- Element ----------
db.products.find({ sizes: { $exists: true } });
db.products.find({ price: { $type: "number" } });
db.customers.find({ age: { $type: ["int", "double"] } });

// ---------- Evaluation ----------
db.customers.find({ name: { $regex: /^a/i } });                      // case-insensitive prefix
db.customers.find({ email: { $regex: "example\\.com$" } });
db.orders.find({ $expr: { $gt: ["$total", 500] } });               // aggregation expression in find
db.products.find({ $expr: { $lt: ["$stock", 20] } });              // compare fields / computed values
db.orders.find({ _id: { $mod: [2, 0] } });                         // even order ids

// $jsonSchema as a query filter (find docs that violate a shape)
db.customers.find({ $nor: [{ $jsonSchema: { required: ["email", "address"] } }] });

// ---------- Arrays ----------
db.customers.find({ tags: "mobile" });                              // array contains value
db.customers.find({ tags: { $all: ["mobile", "vip"] } });           // contains all
db.customers.find({ tags: { $size: 0 } });                          // empty array
db.products.find({ sizes: { $elemMatch: { $gte: 10, $lt: 11 } } });   // ONE element satisfies all conditions
db.orders.find({ items: { $elemMatch: { sku: "P101", qty: { $gte: 2 } } } }); // array of sub-docs
db.orders.find({ "items.sku": "P100" });                            // dot notation into array of docs

// ---------- Projection ----------
db.orders.find({}, { items: { $slice: 1 } });                       // first array element only
db.orders.find({ "items.sku": "P101" }, { "items.$": 1 });          // first matching element (positional)
db.orders.find({}, { items: { $elemMatch: { qty: { $gt: 1 } } } }); // first element matching condition
db.customers.find({}, { name: 1, nameUpper: { $toUpper: "$name" } }); // computed field in projection

// ---------- Collation (case-insensitive / locale-aware) ----------
db.customers.find({ city: "london" }).collation({ locale: "en", strength: 2 });

// ---------- Cursor helpers ----------
db.products.find().sort({ price: 1 }).limit(3).toArray();
db.products.find().forEach(p => print(p.name + " -> " + p.price));

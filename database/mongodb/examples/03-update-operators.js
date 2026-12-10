// 03 - UPDATE OPERATORS: field, array, positional, array filters, pipeline updates
use("shop");

// ---------- Field operators ----------
db.products.updateOne({ _id: "P104" }, { $set: { "specs.cups": 12 } });      // creates embedded field
db.products.updateOne({ _id: "P104" }, { $unset: { "specs.cups": "" } });
db.products.updateOne({ _id: "P104" }, { $inc: { stock: 5 } });
db.products.updateOne({ _id: "P104" }, { $mul: { price: 1.1 } });
db.products.updateOne({ _id: "P104" }, { $min: { price: 89 } });              // only lowers
db.products.updateOne({ _id: "P104" }, { $max: { stock: 10 } });             // only raises
db.products.updateOne({ _id: "P104" }, { $rename: { description: "desc" } });
db.products.updateOne({ _id: "P104" }, { $rename: { desc: "description" } });
db.products.updateOne({ _id: "P104" }, { $currentDate: { lastModified: { $type: "timestamp" } } });

// ---------- Array operators ----------
db.customers.updateOne({ _id: 3 }, { $push: { tags: "newsletter" } });
db.customers.updateOne({ _id: 3 }, { $addToSet: { tags: "newsletter" } });   // no duplicate
db.customers.updateOne({ _id: 3 }, { $push: { tags: { $each: ["a", "b", "c"], $sort: 1, $slice: -4 } } }); // keep last 4
db.customers.updateOne({ _id: 3 }, { $pull: { tags: { $in: ["a", "b", "c", "newsletter"] } } });
db.customers.updateOne({ _id: 3 }, { $pop: { tags: 1 } });                   // remove last (-1 = first)
db.customers.updateOne({ _id: 3 }, { $set: { tags: ["mobile"] } });          // restore

// ---------- Positional operators ----------
// $  : first matching element
db.orders.updateOne({ _id: 1001, "items.sku": "P101" }, { $set: { "items.$.discount": 5 } });
// $[] : every element
db.orders.updateOne({ _id: 1001 }, { $set: { "items.$[].currency": "USD" } });
// $[id] + arrayFilters : elements matching a filter
db.orders.updateMany(
  {},
  { $set: { "items.$[big].bulk": true } },
  { arrayFilters: [{ "big.qty": { $gte: 2 } }] }
);
// clean up
db.orders.updateMany({}, { $unset: { "items.$[].discount": "", "items.$[].currency": "", "items.$[].bulk": "" } });

// ---------- Aggregation-pipeline update (computed from other fields) ----------
db.orders.updateMany({}, [
  { $set: { itemCount: { $sum: "$items.qty" },
            computedTotal: { $sum: { $map: { input: "$items", in: { $multiply: ["$$this.qty", "$$this.price"] } } } } } }
]);
db.orders.find({}, { total: 1, computedTotal: 1, itemCount: 1 });
db.orders.updateMany({}, { $unset: { itemCount: "", computedTotal: "" } });

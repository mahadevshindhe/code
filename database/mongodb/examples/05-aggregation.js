// 05 - AGGREGATION FRAMEWORK
// $match $project $addFields $group $sort $limit $unwind $lookup $facet $bucket $bucketAuto
// $graphLookup $setWindowFields $unionWith $replaceRoot $sortByCount $count $sample $out $merge
use("shop");

// Revenue per customer, excluding cancelled orders
db.orders.aggregate([
  { $match: { status: { $ne: "cancelled" } } },               // filter early to use indexes
  { $group: { _id: "$customerId", orders: { $sum: 1 }, revenue: { $sum: "$total" }, avgOrder: { $avg: "$total" } } },
  { $sort: { revenue: -1 } }
]);

// Units sold per product: $unwind arrays then group
db.orders.aggregate([
  { $unwind: "$items" },
  { $group: { _id: "$items.sku", unitsSold: { $sum: "$items.qty" }, revenue: { $sum: { $multiply: ["$items.qty", "$items.price"] } } } },
  { $sort: { unitsSold: -1 } }
]);

// $lookup = left outer join; pipeline form with let/$expr
db.orders.aggregate([
  { $lookup: { from: "customers", localField: "customerId", foreignField: "_id", as: "customer" } },
  { $unwind: "$customer" },
  { $project: { _id: 1, total: 1, status: 1, customerName: "$customer.name", city: "$customer.city" } }
]);

db.customers.aggregate([
  { $lookup: {
      from: "orders",
      let: { cid: "$_id" },
      pipeline: [
        { $match: { $expr: { $and: [{ $eq: ["$customerId", "$$cid"] }, { $eq: ["$status", "delivered"] }] } } },
        { $project: { _id: 1, total: 1 } }
      ],
      as: "deliveredOrders" } },
  { $addFields: { lifetimeValue: { $sum: "$deliveredOrders.total" } } },
  { $project: { name: 1, lifetimeValue: 1, deliveredOrders: 1 } }
]);

// Expressions: $cond, $switch, $dateToString, $concat, $ifNull, $filter, $map, $reduce
db.orders.aggregate([
  { $project: {
      month: { $dateToString: { format: "%Y-%m", date: "$orderDate" } },
      size: { $switch: { branches: [
        { case: { $gte: ["$total", 1000] }, then: "large" },
        { case: { $gte: ["$total", 100] },  then: "medium" } ], default: "small" } },
      isOpen: { $cond: [{ $in: ["$status", ["pending", "shipped"]] }, true, false] },
      multiQtyItems: { $filter: { input: "$items", cond: { $gt: ["$$this.qty", 1] } } },
      skus: { $map: { input: "$items", in: "$$this.sku" } },
      skuList: { $reduce: { input: "$items.sku", initialValue: "", in: { $concat: ["$$value", "$$this", ";"] } } },
      note: { $ifNull: ["$note", "n/a"] }
  } }
]);

// Monthly sales
db.orders.aggregate([
  { $match: { status: { $ne: "cancelled" } } },
  { $group: { _id: { y: { $year: "$orderDate" }, m: { $month: "$orderDate" } }, sales: { $sum: "$total" } } },
  { $sort: { "_id.y": 1, "_id.m": 1 } }
]);

// $facet: several pipelines over the same input in one pass (e.g. search page facets)
db.products.aggregate([
  { $facet: {
      byCategory: [{ $sortByCount: "$category" }],
      priceBuckets: [{ $bucket: { groupBy: "$price", boundaries: [0, 50, 200, 1000, 5000], default: "other",
                                  output: { count: { $sum: 1 }, names: { $push: "$name" } } } }],
      autoBuckets: [{ $bucketAuto: { groupBy: "$price", buckets: 3 } }],
      outOfStock: [{ $match: { stock: 0 } }, { $count: "n" }]
  } }
]);

// $graphLookup: recursive traversal (org chart: everyone reporting up to CEO)
db.employees.aggregate([
  { $match: { name: "Tom" } },
  { $graphLookup: { from: "employees", startWith: "$managerId", connectFromField: "managerId",
                    connectToField: "_id", as: "chain", depthField: "level" } },
  { $project: { name: 1, chain: { name: 1, title: 1, level: 1 } } }
]);

// $setWindowFields: running total & rank per customer (window functions)
db.orders.aggregate([
  { $setWindowFields: {
      partitionBy: "$customerId",
      sortBy: { orderDate: 1 },
      output: {
        runningTotal: { $sum: "$total", window: { documents: ["unbounded", "current"] } },
        orderSeq: { $documentNumber: {} }
      } } },
  { $project: { customerId: 1, orderDate: 1, total: 1, runningTotal: 1, orderSeq: 1 } }
]);

// $unionWith: UNION ALL of two collections
db.customers.aggregate([
  { $project: { _id: 0, name: 1, kind: "customer" } },
  { $unionWith: { coll: "employees", pipeline: [{ $project: { _id: 0, name: 1, kind: "employee" } }] } }
]);

// $replaceRoot: promote embedded doc
db.customers.aggregate([{ $replaceRoot: { newRoot: { $mergeObjects: [{ name: "$name" }, "$address"] } } }]);

// Average rating per product joined with product name
db.reviews.aggregate([
  { $group: { _id: "$productId", avgRating: { $avg: "$rating" }, reviews: { $sum: 1 } } },
  { $lookup: { from: "products", localField: "_id", foreignField: "_id", as: "p" } },
  { $project: { product: { $first: "$p.name" }, avgRating: { $round: ["$avgRating", 1] }, reviews: 1 } }
]);

db.products.aggregate([{ $sample: { size: 2 } }]);   // random docs

// Materialize results: $out replaces a collection, $merge upserts into one (incremental materialized view)
db.orders.aggregate([
  { $group: { _id: "$customerId", revenue: { $sum: "$total" } } },
  { $out: "customer_revenue_snapshot" }
]);
db.orders.aggregate([
  { $match: { status: "delivered" } },
  { $group: { _id: "$customerId", delivered: { $sum: "$total" } } },
  { $merge: { into: "customer_stats", on: "_id", whenMatched: "merge", whenNotMatched: "insert" } }
]);
db.customer_stats.find();

// Large pipelines: allowDiskUse lets blocking stages ($sort/$group) spill past 100MB RAM limit
db.orders.aggregate([{ $sort: { total: -1 } }], { allowDiskUse: true });

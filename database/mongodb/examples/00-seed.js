// 00 - SEED DATA  (run first; safe to re-run, it drops and recreates)
// Database: shop  — collections: customers, products, orders, reviews, employees, stores
use("shop");

db.customers.drop(); db.products.drop(); db.orders.drop();
db.reviews.drop(); db.employees.drop(); db.stores.drop();

db.customers.insertMany([
  { _id: 1, name: "Asha Rao",     email: "asha@example.com",  age: 31, city: "Bengaluru", tier: "gold",
    tags: ["early-adopter", "mobile"], address: { street: "12 MG Road", zip: "560001", country: "IN" },
    createdAt: ISODate("2024-01-15") },
  { _id: 2, name: "Ben Carter",   email: "ben@example.com",   age: 45, city: "London",    tier: "silver",
    tags: ["desktop"], address: { street: "5 Baker St", zip: "NW1", country: "UK" },
    createdAt: ISODate("2024-03-02") },
  { _id: 3, name: "Chen Wei",     email: "chen@example.com",  age: 27, city: "Singapore", tier: "bronze",
    tags: ["mobile"], address: { street: "1 Orchard Rd", zip: "238801", country: "SG" },
    createdAt: ISODate("2024-06-20") },
  { _id: 4, name: "Diya Patel",   email: "diya@example.com",  age: 38, city: "Mumbai",    tier: "gold",
    tags: ["mobile", "vip"], address: { street: "9 Marine Dr", zip: "400002", country: "IN" },
    createdAt: ISODate("2023-11-11") },
  { _id: 5, name: "Erik Larsen",  email: "erik@example.com",  age: 52, city: "Oslo",      tier: "silver",
    tags: [], address: { street: "3 Karl Johans gate", zip: "0154", country: "NO" },
    createdAt: ISODate("2024-08-05") }
]);

db.products.insertMany([
  { _id: "P100", name: "Laptop Pro 14",     category: "electronics", price: 1499, stock: 25,
    specs: { ram: 16, storage: 512 }, tags: ["laptop", "work"],
    description: "Lightweight laptop with long battery life" },
  { _id: "P101", name: "Wireless Mouse",    category: "electronics", price: 29,   stock: 300,
    specs: { dpi: 1600 }, tags: ["accessory"], description: "Ergonomic wireless mouse" },
  { _id: "P102", name: "Running Shoes",     category: "sports",      price: 120,  stock: 80,
    sizes: [7, 8, 9, 10, 11], tags: ["running", "shoes"], description: "Cushioned shoes for long runs" },
  { _id: "P103", name: "Yoga Mat",          category: "sports",      price: 35,   stock: 0,
    tags: ["yoga"], description: "Non-slip yoga mat" },
  { _id: "P104", name: "Coffee Maker",      category: "home",        price: 89,   stock: 40,
    tags: ["kitchen", "coffee"], description: "Drip coffee maker with timer" },
  { _id: "P105", name: "Noise Cancelling Headphones", category: "electronics", price: 349, stock: 15,
    tags: ["audio", "travel"], description: "Over-ear headphones with active noise cancelling" }
]);

db.orders.insertMany([
  { _id: 1001, customerId: 1, status: "delivered", orderDate: ISODate("2024-09-01"),
    items: [ { sku: "P100", qty: 1, price: 1499 }, { sku: "P101", qty: 2, price: 29 } ], total: 1557 },
  { _id: 1002, customerId: 2, status: "shipped",   orderDate: ISODate("2024-09-03"),
    items: [ { sku: "P102", qty: 1, price: 120 } ], total: 120 },
  { _id: 1003, customerId: 1, status: "pending",   orderDate: ISODate("2024-09-10"),
    items: [ { sku: "P104", qty: 1, price: 89 }, { sku: "P101", qty: 1, price: 29 } ], total: 118 },
  { _id: 1004, customerId: 3, status: "cancelled", orderDate: ISODate("2024-09-12"),
    items: [ { sku: "P103", qty: 2, price: 35 } ], total: 70 },
  { _id: 1005, customerId: 4, status: "delivered", orderDate: ISODate("2024-10-02"),
    items: [ { sku: "P105", qty: 1, price: 349 }, { sku: "P100", qty: 1, price: 1499 } ], total: 1848 },
  { _id: 1006, customerId: 4, status: "delivered", orderDate: ISODate("2024-10-15"),
    items: [ { sku: "P102", qty: 2, price: 120 } ], total: 240 },
  { _id: 1007, customerId: 5, status: "shipped",   orderDate: ISODate("2024-11-01"),
    items: [ { sku: "P104", qty: 1, price: 89 } ], total: 89 }
]);

db.reviews.insertMany([
  { productId: "P100", customerId: 1, rating: 5, comment: "Fast and light, great battery" },
  { productId: "P100", customerId: 4, rating: 4, comment: "Great laptop, a bit pricey" },
  { productId: "P102", customerId: 2, rating: 3, comment: "Comfortable but wore out quickly" },
  { productId: "P105", customerId: 4, rating: 5, comment: "Noise cancelling is amazing on flights" }
]);

// Hierarchy for $graphLookup
db.employees.insertMany([
  { _id: 1, name: "Meera",  title: "CEO",          managerId: null },
  { _id: 2, name: "Rahul",  title: "CTO",          managerId: 1 },
  { _id: 3, name: "Sara",   title: "Eng Manager",  managerId: 2 },
  { _id: 4, name: "Tom",    title: "Engineer",     managerId: 3 },
  { _id: 5, name: "Uma",    title: "Engineer",     managerId: 3 }
]);

// GeoJSON points for geospatial queries
db.stores.insertMany([
  { name: "MG Road Store",     location: { type: "Point", coordinates: [77.6070, 12.9750] } },
  { name: "Koramangala Store", location: { type: "Point", coordinates: [77.6245, 12.9352] } },
  { name: "Whitefield Store",  location: { type: "Point", coordinates: [77.7500, 12.9698] } }
]);

print("Seeded: " + db.getCollectionNames().sort().join(", "));

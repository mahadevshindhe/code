// 06 - SCHEMA VALIDATION with $jsonSchema (validationLevel / validationAction)
use("shop");

db.payments.drop();
db.createCollection("payments", {
  validator: {
    $jsonSchema: {
      bsonType: "object",
      required: ["orderId", "amount", "method", "status"],
      additionalProperties: true,
      properties: {
        orderId: { bsonType: "int", description: "order _id" },
        amount:  { bsonType: ["double", "int", "decimal"], minimum: 0 },
        currency:{ enum: ["USD", "INR", "EUR"] },
        method:  { enum: ["card", "upi", "wallet"] },
        status:  { enum: ["authorized", "captured", "refunded"] },
        card: {
          bsonType: "object",
          required: ["last4"],
          properties: { last4: { bsonType: "string", pattern: "^[0-9]{4}$" } }
        }
      }
    }
  },
  validationLevel: "strict",   // strict = all inserts/updates; moderate = only docs that are already valid
  validationAction: "error"    // error = reject; warn = log only (useful while migrating)
});

db.payments.insertOne({ orderId: 1001, amount: NumberDecimal("1557.00"), currency: "USD", method: "card",
                        status: "captured", card: { last4: "4242" } });           // OK

try {
  db.payments.insertOne({ orderId: 1002, amount: -5, method: "cash", status: "captured" });
} catch (e) {
  print("Rejected as expected: " + e.message);
  // e.errInfo.details explains exactly which rule failed
}

// Change validation on an existing collection
db.runCommand({ collMod: "payments", validationAction: "warn" });
db.runCommand({ collMod: "payments", validationAction: "error" });

// Inspect current validator
db.getCollectionInfos({ name: "payments" })[0].options.validator;

// Bypass (needs bypassDocumentValidation privilege) — e.g. data migrations
db.payments.insertOne({ orderId: 9, amount: 1, method: "legacy", status: "captured" }, { bypassDocumentValidation: true });
db.payments.deleteOne({ orderId: 9 });

// Find existing docs that do not match the schema (before tightening it)
db.payments.find({ $nor: [db.getCollectionInfos({ name: "payments" })[0].options.validator] });

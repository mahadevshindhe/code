// 12 - SECURITY: users, built-in & custom roles, least privilege
// NOTE: the local docker setup runs without --auth so these users are created but not enforced.
// In production: enable auth (SCRAM/x.509/LDAP/OIDC), TLS, network allow-lists, encryption at rest,
// auditing, and Client-Side Field Level Encryption / Queryable Encryption for sensitive fields.
// Passwords below are demo placeholders for a local lab only.
use("admin");

["appUser", "reportUser", "opsUser"].forEach(u => { if (db.getUser(u)) db.dropUser(u); });
if (db.getRole("orderClerk")) db.dropRole("orderClerk");

// Built-in roles
db.createUser({ user: "appUser",    pwd: "demo-app-pw",    roles: [{ role: "readWrite", db: "shop" }] });
db.createUser({ user: "reportUser", pwd: "demo-report-pw", roles: [{ role: "read", db: "shop" }] });
db.createUser({ user: "opsUser",    pwd: "demo-ops-pw",    roles: ["clusterMonitor", { role: "dbAdmin", db: "shop" }] });

// Custom role: fine-grained privileges (only find/insert/update on orders, no delete)
db.createRole({
  role: "orderClerk",
  privileges: [{ resource: { db: "shop", collection: "orders" }, actions: ["find", "insert", "update"] }],
  roles: []
});
db.grantRolesToUser("appUser", [{ role: "orderClerk", db: "admin" }]);
db.revokeRolesFromUser("appUser", [{ role: "orderClerk", db: "admin" }]);

db.getUsers();
db.getRole("orderClerk", { showPrivileges: true });
db.runCommand({ connectionStatus: 1 });   // who am I / my roles

// Rotate credentials
db.changeUserPassword("reportUser", "demo-report-pw-2");

// App connection string with auth:
// mongodb://appUser:<password>@host1,host2,host3/shop?replicaSet=rs0&authSource=admin&tls=true

// Field-level hiding via views: see customers_public in 11-special-collections.js

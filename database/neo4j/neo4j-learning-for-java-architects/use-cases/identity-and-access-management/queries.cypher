// IAM queries. Load dataset.cypher first.

// Q1 — Effective permissions of a user (same as UseCaseQueryService.IAM_PERMISSIONS)
// *0..5 means "the user itself, or any group up to 5 levels up".
// Expected for u-carol: read payroll-db, write payroll-db (payroll-admin), read wiki (employee)
MATCH (u:User {id: 'u-carol'})-[:MEMBER_OF*0..5]->(holder)-[:HAS_ROLE]->(r:Role)-[:GRANTS]->(perm:Permission)-[:ON]->(res:Resource)
RETURN DISTINCT perm.action AS action, res.name AS resource, r.name AS viaRole
ORDER BY resource, action;

// Q2 — Authorization check: can Bob write to payroll-db? Expected: false
RETURN EXISTS {
  MATCH (:User {id: 'u-bob'})-[:MEMBER_OF*0..5]->()-[:HAS_ROLE]->(:Role)-[:GRANTS]->(:Permission {action: 'write'})-[:ON]->(:Resource {name: 'payroll-db'})
} AS bobCanWritePayroll;

// Q3 — Why does Carol have write access? Show the exact grant path (explainability for auditors).
MATCH path = (:User {id: 'u-carol'})-[:MEMBER_OF*0..5]->()-[:HAS_ROLE]->()-[:GRANTS]->(:Permission {action: 'write'})-[:ON]->(:Resource {name: 'payroll-db'})
RETURN [n IN nodes(path) | coalesce(n.name, n.action)] AS grantPath;

// Q4 — Reverse question: who can read payroll-db? Expected: Alice (auditor), Carol (payroll-admin)
MATCH (u:User)-[:MEMBER_OF*0..5]->()-[:HAS_ROLE]->(r:Role)-[:GRANTS]->(:Permission {action: 'read'})-[:ON]->(:Resource {name: 'payroll-db'})
RETURN u.name AS user, collect(DISTINCT r.name) AS roles
ORDER BY user;

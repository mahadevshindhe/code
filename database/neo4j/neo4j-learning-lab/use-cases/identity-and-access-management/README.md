# Use Case: Identity and Access Management

## Business problem

"Can user U perform action A on resource R, and **why**?" In real organisations, permissions flow through **nested groups**, roles, inheritance and resource hierarchies. Relational IAM schemas answer this with recursive CTEs that are hard to write, hard to index and slow to audit. In a graph, authorization is a **path-existence question**, and the path is the audit evidence.

## Graph model

```mermaid
graph LR
    U((User)) -- MEMBER_OF --> G1((Group))
    G1 -- MEMBER_OF --> G2((Group))
    G1 -- HAS_ROLE --> R1[Role]
    G2 -- HAS_ROLE --> R2[Role]
    U -- HAS_ROLE --> R3[Role]
    R1 -- GRANTS --> PM[Permission<br/>action]
    PM -- ON --> RES[(Resource)]
```

Sample data ([dataset.cypher](dataset.cypher)):

- **Carol** is a member of *Payroll Team*, which is a member of *All Staff*.
- *Payroll Team* has the role *payroll-admin* (read and write `payroll-db`). *All Staff* has *employee* (read `wiki`).
- **Alice** has the role *auditor* directly (read `payroll-db`). **Bob** is only in *All Staff*.

## Architecture

```mermaid
graph LR
    APP[Business service] -- "PEP: can(user, action, resource)?" --> AUTHZ[Authorization service<br/>Spring Boot + Neo4j]
    AUTHZ --> N[(Neo4j)]
    HR[HR / IdP sync<br/>SCIM, LDAP] -- "users, groups" --> N
    ADMIN[Access admin UI] -- "role grants" --> AUTHZ
    AUDIT[Auditors] -- "why does X have access?" --> AUTHZ
    AUTHZ -. "cache decisions, short TTL" .-> C[(Cache)]
```

Neo4j is the **policy information point**: it holds the entitlement graph. The decision is one traversal.

## Queries and expected output (verified)

| Query | Result |
|---|---|
| Q1 Carol's effective permissions | read payroll-db (payroll-admin), write payroll-db (payroll-admin), read wiki (employee) |
| Q2 Can Bob write payroll-db? | `false` |
| Q3 Why can Carol write payroll-db? | `[Carol, Payroll Team, payroll-admin, write, payroll-db]` |
| Q4 Who can read payroll-db? | Alice [auditor], Carol [payroll-admin] |

```cypher
// The core authorization traversal. *0..5 also covers roles assigned directly to the user.
MATCH (u:User {id: $userId})-[:MEMBER_OF*0..5]->(holder)-[:HAS_ROLE]->(r:Role)-[:GRANTS]->(perm:Permission)-[:ON]->(res:Resource)
RETURN DISTINCT perm.action AS action, res.name AS resource, r.name AS viaRole
ORDER BY resource, action
```

## Spring Boot implementation

`UseCaseQueryService.permissions(userId)` serves `GET /api/use-cases/iam/users/u-carol/permissions`:

```json
[ {"action":"read","resource":"payroll-db","viaRole":"payroll-admin"},
  {"action":"write","resource":"payroll-db","viaRole":"payroll-admin"},
  {"action":"read","resource":"wiki","viaRole":"employee"} ]
```

To plug this into Spring Security, implement a custom `AuthorizationManager` or a `@PreAuthorize("@authz.can(authentication, 'write', #resource)")` bean that runs the Q2 `EXISTS {}` query. It returns a boolean and stops at the first matching path.

## Enterprise considerations

- **Latency:** authorization sits on every request. Index `User.id` and `Resource.name`, bound the group depth, and cache decisions for seconds (not hours: revocation must take effect quickly).
- **Deny rules:** model them explicitly (`-[:DENIES]->`) and evaluate deny before allow in the same query.
- **Separation of duties:** "nobody may hold both *payment-approver* and *payment-creator*" is a simple pattern query, which makes it ideal for continuous compliance checks.
- **Neo4j's own RBAC** (Enterprise) secures *the database*. This use case models *your application's* access rules. Do not confuse the two.
- **Source of truth:** usually the IdP (Entra ID, Okta, LDAP). Sync it to the graph with idempotent `MERGE`, and reconcile periodically.

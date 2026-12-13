# 11: Security and Governance

## 1. What is it?

Authentication, authorization, encryption, auditing and data governance for Neo4j, and for the applications using it.

## 2. Why do we need it?

Graphs concentrate **relationships between people, accounts and assets**. This is often more sensitive than the entities themselves (who knows whom, who accessed what). Breaches and Cypher injection have a graph-wide blast radius.

## 3. How does it work internally?

- **Authentication:** native users in the `system` database (bcrypt-hashed passwords). Enterprise adds LDAP/AD, SSO via OIDC (Entra ID, Okta, Keycloak) and Kerberos.
- **Authorization:** Community has a single privileged level: every authenticated user is effectively an admin. **Enterprise RBAC** offers built-in roles (`reader`, `editor`, `publisher`, `architect`, `admin`) and fine-grained privileges: per database, per label/relationship type, per property, and traversal-only access.
- **Encryption:** TLS for Bolt and HTTPS through SSL policies. Encryption at rest is done at the volume/disk level, or by the cloud (Aura encrypts at rest).

## 4. Important concepts

### Community vs Enterprise security

| Capability | Community | Enterprise |
|---|---|---|
| Native users, password auth | yes (single admin user in practice) | yes |
| Multiple users with different rights | no | yes |
| RBAC, fine-grained (label/property-level) | no | yes |
| LDAP / OIDC SSO | no | yes |
| Security event log (`security.log`) | basic | yes |
| TLS (Bolt/HTTPS) | yes | yes |
| Property-based access control | no | yes |

### Fine-grained RBAC example (Enterprise)

```cypher
CREATE ROLE fraudAnalyst;
GRANT ACCESS ON DATABASE neo4j TO fraudAnalyst;
GRANT MATCH {*} ON GRAPH neo4j NODES Person, Device TO fraudAnalyst;
DENY READ {ssn, dateOfBirth} ON GRAPH neo4j NODES Person TO fraudAnalyst;   // property-level
GRANT TRAVERSE ON GRAPH neo4j RELATIONSHIPS USES TO fraudAnalyst;          // may traverse, not read
CREATE USER alice SET PASSWORD $pw CHANGE REQUIRED;
GRANT ROLE fraudAnalyst TO alice;
```

### Cypher injection

Same class as SQL injection:

```java
// VULNERABLE
"MATCH (c:Customer) WHERE c.name = '" + name + "' RETURN c"
// name = "x' OR 1=1 WITH c MATCH (n) DETACH DELETE n //"

// SAFE
neo4jClient.query("MATCH (c:Customer) WHERE c.name = $name RETURN c").bind(name).to("name")
```

Labels, relationship types and property **names** cannot be parameters. If they come from input, validate them against an allowlist, or quote them with the Cypher-DSL `SchemaNames.sanitize()`. In this project the only formatted value is a validated `int` depth.

### Secrets

- Never commit passwords. This repository uses `.env` (git-ignored) plus `.env.example`. Spring reads it via `spring.config.import`. Production uses a vault or Kubernetes Secrets.
- Rotate the application user password; on Enterprise, use separate users per service.

### Governance

- **Schema governance:** constraints in version control (`scripts/01-schema.cypher`, `SchemaInitializer`), reviewed like DDL.
- **Data lineage / provenance:** store `source`, `ingestedAt`, `confidence` on nodes and relationships created by pipelines.
- **GDPR erasure:** `DETACH DELETE` the person and **derived** nodes (identifiers unique to them). Check the relationships to shared nodes, and purge backups according to policy.
- **Classification:** labels like `:PII` let you find and audit sensitive nodes.

## 5. Architecture explanation

```mermaid
graph LR
    U[End user] -- OAuth2/JWT --> API[Spring Boot API<br/>Spring Security]
    API -- "TLS (bolt+s), service account,<br/>least privilege role" --> N[(Neo4j)]
    ADM[DBA] -- "SSO (Enterprise), MFA" --> N
    N -- "security.log, query.log" --> SIEM[SIEM]
    VAULT[Secret store] -. password .-> API
```

The **application** authorises end users. **Neo4j RBAC** limits what each *service account* (and each human analyst) can do. Defence in depth.

## 6. Real-world use cases

- Fraud analysts may traverse identity links, but not read raw SSNs (property-level deny).
- A multi-tenant SaaS: one database per tenant (Enterprise), or a tenant id plus mandatory filters enforced in the repository layer.

## 7. Comparison with RDBMS

| | PostgreSQL | Neo4j Enterprise |
|---|---|---|
| Granularity | Table, column, row (RLS) | Database, label/type, property; traverse vs read |
| Row-level security | RLS policies | Property-based access control, label-based rules |
| Community/OSS | Full RBAC in OSS | **RBAC is Enterprise-only** |

## 8. Java and Spring Boot implementation

```yaml
spring.neo4j:
  uri: neo4j+s://graph.internal:7687        # TLS, CA-verified
  authentication:
    username: ${NEO4J_USERNAME}             # a service account, not 'neo4j'
    password: ${NEO4J_PASSWORD}             # from a vault / env, never from a file in git
```

Restrict actuator exposure in production (`show-details: when-authorized`), and protect Swagger UI or disable it (`springdoc.swagger-ui.enabled=false`).

## 9. Best practices

- TLS everywhere outside localhost.
- No application uses the `neo4j` admin user (Enterprise: dedicated users and roles).
- Parameters only. Allowlist dynamic labels.
- Network isolation: Bolt only from the app subnets; Browser off or VPN-only.
- Audit and alert on authentication failures and privilege changes.

## 10. Common mistakes

- Shipping Community with the default user exposed to the network.
- Committing `.env` or `application-prod.yml` with credentials.
- Logging Cypher with parameters at DEBUG in production (PII in logs).
- Assuming Community has RBAC.

## 11. When should a Solution Architect care?

If you need per-user or per-team database access, regulated data, or SSO into the database, you need **Enterprise** (or Aura). That is a licensing decision to make early.

## 12. Interview questions

1. What security features are missing in Community, and how do you compensate?
2. How do you prevent Cypher injection when the label is dynamic?
3. How would you implement GDPR erasure in a graph with shared nodes?
4. Traverse vs read privileges: what is the difference?
5. Where should end-user authorization live: in the app or in Neo4j RBAC?

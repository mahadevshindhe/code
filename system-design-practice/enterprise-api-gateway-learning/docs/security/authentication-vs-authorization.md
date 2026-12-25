# Authentication vs Authorization

## 1. What is the concept?

**Authentication** establishes who is calling. **Authorisation** decides what that identity may do to a specific resource. The first is generic, the second needs domain knowledge.

## 2. Why is it required?

The split determines placement. Authentication centralises well at the gateway. Full authorisation does not, because the gateway does not know which account belongs to whom.

## 3. Business problem it solves

Broken object-level authorisation tops the OWASP API Security Top 10 (2023). It happens when a team assumes the gateway "did security".

## 4. Architecture and design

| Level | Example | Where |
|---|---|---|
| Authentication | Token is genuine | Gateway and service |
| Coarse authorisation | `admin` role for `/admin/**` | Gateway |
| Function level | May approve refunds | Service |
| Object level | Owns payment 42 | Service, using its data |
| Field level | May see full card number | Service |

See [ADR-002](../architecture-decisions/adr-002-centralized-security.md) for the decision taken here.

## 5. How it works internally

The gateway authenticates and checks coarse rules, then relays the token. The service validates the token again and evaluates `payment.customerId == token.sub`. Best practice is to put the ownership condition in the query (`WHERE id = ? AND customer_id = ?`), which leaves no window between load and check, and to answer 404 when existence itself is sensitive.

## 6. Real-world enterprise example

A tester changed `/payments/1001` to `/payments/1002` with a valid token and saw another customer's payment. The gateway had worked perfectly. The payment service had no ownership check.

## 7. Architecture diagram

```mermaid
sequenceDiagram
  participant C as Customer A
  participant G as Gateway
  participant P as Payment service
  C->>G: GET /payments/1002 with valid token
  G->>G: Authentication OK, role customer OK
  G->>P: Forward token
  P->>P: Is payment 1002 owned by A?
  P-->>G: 404, not owned
  G-->>C: 404
```

## 8. Advantages and disadvantages

**Advantages**

- Clear placement avoids both gaps and duplication
- Coarse checks at the edge shed invalid traffic early

**Disadvantages**

- Two layers to configure and test
- Policy is visible in two places

## 9. Design considerations

- Decide deny-by-default at both layers.
- Log denials with subject, action and resource, not the token.
- For complex rules consider a policy engine, but keep the data lookup in the service.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Role check only | Any customer reads any customer's data; add ownership checks |
| Returning 403 for others' objects | Confirms existence; consider 404 |
| Trusting `X-User-Id` from the network | Derive identity from the validated token |

## 11. When to use and when not to use

**Good fit**

- Gateway for authentication and coarse role rules
- Services for function, object and field level

**Poor fit or caution**

- Never object-level rules in gateway filters

## 12. Related practical labs

- [Lab 02 – Keycloak and JWT Security](../../labs/02-keycloak-jwt-security/README.md)
- [Lab 05 – Kong Gateway OSS](../../labs/05-kong-api-gateway/README.md)

## 13. Interview questions

1. **Why not do all authorisation at the gateway?**<br/>It lacks domain data; importing that data makes the gateway a coupled monolith.
2. **How do you test object-level authorisation?**<br/>Two users, each requesting the other's objects, for every endpoint and method.
3. **Where do scopes fit?**<br/>Scopes limit what the client may do on the user's behalf; roles and ownership limit the user. Both must pass.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)

# Role-Based Access Control

## 1. What is the concept?

RBAC grants permissions to roles and roles to identities. Access depends on role membership and not on individual grants.

## 2. Why is it required?

Direct grants to thousands of users cannot be reviewed. Roles give auditors and managers a unit they can understand.

## 3. Business problem it solves

It supports joiner-mover-leaver processes and segregation of duties, for example that the person who creates a payment batch cannot approve it.

## 4. Architecture and design

| Model | Decides on | Good for | Weakness |
|---|---|---|---|
| RBAC | Role | Stable job functions | Role explosion |
| ABAC | Attributes | Region, amount, time | Hard to audit |
| ReBAC | Relationships | Sharing, hierarchies | Extra infrastructure |

Enterprise systems typically use RBAC for coarse access, plus ownership or attribute checks in services.

## 5. How it works internally

Roles arrive as token claims and are converted to authorities. The gateway applies path rules; services apply method rules on **permissions**.

| Endpoint | Public | customer | admin |
|---|---|---|---|
| `GET /api/v1/catalog` | yes | yes | yes |
| `GET /api/v1/customers/me` | no | yes | yes |
| `GET /api/v1/customers` | no | no | yes |
| `DELETE /api/v1/customers/{id}` | no | no | yes |

Because roles sit inside the token, a role change takes effect only when the token is renewed.

## 6. Real-world enterprise example

A bank grew to 1,400 roles by encoding branch and limit in the name (`APPROVER_LEEDS_10K`). It returned to 35 roles, and moved branch and limit to attributes evaluated in the approval service.

## 7. Architecture diagram

```mermaid
flowchart LR
  U1["Asha"] --> R1["Role: customer"]
  U2["Ben"] --> R2["Role: admin"]
  R1 --> P1["customer:read-own"]
  R2 --> P2["customer:read-all"]
  R2 --> P3["customer:delete"]
  P1 & P2 & P3 --> S["Service checks permission,<br/>then ownership"]
```

## 8. Advantages and disadvantages

**Advantages**

- Easy to explain and audit
- Maps to identity-provider groups

**Disadvantages**

- Coarse; cannot express ownership
- Role explosion without discipline

## 9. Design considerations

- Check permissions in code and map roles to them in one place.
- Review role membership periodically, and alert on admin grants.
- Require step-up authentication for destructive admin actions.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Hard-coded role names across services | Renaming needs many releases; check permissions |
| Context encoded in role names | Use attributes |
| Admin implies everything | Breaks segregation of duties |

## 11. When to use and when not to use

**Good fit**

- Stable organisational functions
- Coarse gateway path rules

**Poor fit or caution**

- Resource sharing between users; use relationship-based control

## 12. Related practical labs

- [Lab 02 – Keycloak and JWT Security](../../labs/02-keycloak-jwt-security/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **How do you stop role explosion?**<br/>Keep roles to job functions and express context as attributes.
2. **When does a role change take effect?**<br/>At the next token issue, unless you introspect or revoke.
3. **Where do you enforce segregation of duties?**<br/>In the service or workflow, comparing the actor with the creator.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)

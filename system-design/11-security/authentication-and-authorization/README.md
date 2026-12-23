# Authentication and Authorization

> Status: DONE. Notes only, no runnable code.

## 1. Concept

| | **Authentication (AuthN)** | **Authorization (AuthZ)** |
|---|---|---|
| Question | Who are you? | May you do *this* to *that*? |
| Happens | Once per session or token | On **every** request |
| Input | Password, passkey, certificate | Identity, action, resource, context |
| HTTP failure | `401 Unauthorized` (really: unauthenticated) | `403 Forbidden`, or `404` to hide existence |
| Owned by | Identity provider | The service that owns the data |

```mermaid
flowchart LR
    R["Request"] --> A{"Valid credential?"}
    A -->|no| E1["401"]
    A -->|yes| B{"May this role or scope<br/>use this function?"}
    B -->|no| E2["403"]
    B -->|yes| C{"May this user touch<br/>this object?"}
    C -->|no| E3["404 or 403"]
    C -->|yes| D["Do it, write audit entry"]
```

The third check is the one most often missing.

## 2. Why It Matters for an Architect

- **Broken access control is number 1 in the OWASP Top 10**, and no framework can solve it alone, because only your domain knows who owns what.
- **The permission model is hard to change later.** Roles spread through code, tokens, databases and user interfaces.
- **Building your own login is rarely worth it.** Reset flows, MFA, lockout and breach detection are a product of their own.
- **It is audited.** You must be able to answer "who could see this record in March?".

## 3. Scenario: Choosing Login Factors

A factor is something you **know**, **have** or **are**. Multi-factor means factors of *different* kinds.

| Method | Phishing-resistant | Notes |
|---|---|---|
| Password | No | Reused and stolen; never the only factor for sensitive systems |
| Password + SMS code | No | Better than nothing; SIM swapping |
| Password + authenticator app (TOTP) | No | A fake site can relay the code in real time |
| **Passkey (WebAuthn)** | **Yes** | A key pair bound to the site's domain, unlocked by device PIN or biometrics |
| Client certificate | Yes | Services and managed devices |

```mermaid
sequenceDiagram
    participant U as User device
    participant S as Server
    S->>U: random challenge
    Note over U: unlock with PIN or biometrics
    U->>U: sign challenge + site origin with private key
    U-->>S: signature
    S->>S: verify with stored public key
    Note over U,S: a fake site has another origin,<br/>so its signature is useless
```

The server stores only a public key, so a database leak reveals nothing usable. Plan **account recovery** just as carefully: attackers use the weakest path in.

**Step-up authentication** asks for a stronger or fresh factor only for risky actions, such as changing a payout account.

## 4. Scenario: Storing Passwords

If you must store passwords, use a **slow, salted** hash. Fast hashes such as SHA-256 allow billions of guesses per second on a GPU.

| Algorithm | Time per hash (one laptop) | Comment |
|---|---|---|
| bcrypt, strength 10 (Spring's default) | about 107 ms | Accepts 72 bytes at most |
| bcrypt, strength 12 | about 570 ms | Each step doubles the work |
| Argon2id, Spring's 5.8 defaults | about 127 ms | Also needs memory, which hurts GPUs; requires Bouncy Castle |

```java
@Bean
PasswordEncoder passwordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
}
// stores "{bcrypt}$2a$10$..." - the prefix lets you change algorithms later
```

Architectural consequences:

- **Login costs CPU on purpose.** At 100 ms each, 100 logins/s need about 10 cores. Rate-limit the endpoint, or it becomes a cheap denial-of-service target.
- **Upgrade on login:** the only moment you see the password. `upgradeEncoding` tells you when to hash again.
- Check new passwords against known breaches. Prefer length to complicated character rules.
- Return the same message and take the same time for "unknown user" and "wrong password".

## 5. Scenario: Session or Token?

```mermaid
flowchart TB
    subgraph S["Server-side session"]
        B1["Browser<br/>cookie = random ID"] --> A1["Any instance"] --> R1[("Session store<br/>who, roles, expiry")]
    end
    subgraph T["Self-contained token"]
        B2["Client<br/>signed token"] --> A2["Any instance<br/>checks signature locally"]
    end
```

| | Session cookie | Self-contained token (JWT) |
|---|---|---|
| Logout and revocation | Immediate: delete the record | Difficult until expiry |
| State | Shared store, such as Redis | None |
| Best for | Browsers | Service-to-service, mobile, third-party APIs |
| Main risk | CSRF | Theft; long lifetimes |

A common and good combination: a **session cookie between browser and BFF, tokens behind it**. See [OAuth2 / OIDC / JWT](../oauth2-oidc-jwt).

Set `Secure`, `HttpOnly` and `SameSite` on session cookies, and change the session ID at login to prevent session fixation (Spring Security does this).

> **Code:** [`SessionStore`](../../01-fundamentals/scalability/src/main/java/com/sysdesign/scalability/stateless/SessionStore.java) shows why sessions belong outside the instance.

## 6. Scenario: The Order That Belongs to Someone Else

Alice opens `/api/orders/1`, changes the number to 2 and sees Bob's order. She was logged in, and her role allows reading orders. This is **IDOR** (insecure direct object reference), or broken object-level authorization.

```java
// Vulnerable: checks that the order exists, not whose it is
return ResponseEntity.of(orders.findById(id));

// Safe: ownership is part of the query, and the owner comes from the verified token
return ResponseEntity.of(orders.findByIdAndCustomerId(id, jwt.getSubject()));
```

In a test with Alice's token, her order returned 200 and Bob's returned **404**.

- Take the user or tenant ID from the **verified identity**, never from a parameter, body or custom header.
- Put the rule into the **query**, so that nobody can forget the `if` afterwards.
- UUIDs instead of 1, 2, 3 make guessing harder. They are **not** authorization.
- Write a test with two users for every endpoint that takes an ID.

## 7. Choosing a Permission Model

| Model | Decision based on | Example | Breaks down when |
|---|---|---|---|
| **RBAC** (roles) | The user's role | `SUPPORT` may refund | Roles multiply: `SUPPORT_EU_READONLY_NIGHT` |
| **ABAC** (attributes) | User, resource and context | Same region, amount < 500, office hours | Nobody can say who has access |
| **ReBAC** (relationships) | A graph of relations | Editor of a folder may edit its files | Needs its own store and consistency model |
| **ACL** | A list on each object | This file: Ann read, Bob write | Many objects to update |

```mermaid
flowchart TB
    Q1{"Do permissions depend<br/>on the object?"} -->|no| RBAC["RBAC"]
    Q1 -->|yes| Q2{"Simple owner<br/>or tenant rule?"}
    Q2 -->|yes| OWN["RBAC + ownership in the query"]
    Q2 -->|no| Q3{"Sharing, hierarchies,<br/>groups in groups?"}
    Q3 -->|yes| REBAC["ReBAC<br/>OpenFGA, SpiceDB"]
    Q3 -->|no| ABAC["ABAC with a policy engine<br/>OPA, Cedar"]
```

Start with **RBAC plus ownership**. In code, check **permissions** (`refund:create`), not role names. Then a new role is only configuration.

### Where is the decision made?

| Place | Suitable for |
|---|---|
| Gateway | Is there a valid token? Coarse scopes |
| Service | Function and object rules: **always here** |
| Policy engine | Rules shared across services, reviewed by auditors |
| Database | Last line of defence for tenants |

## 8. Scenario: Many Tenants, One Database

One forgotten `WHERE tenant_id = ?` shows a customer another company's data. Add a second barrier. PostgreSQL row-level security applies the filter to every query:

```sql
ALTER TABLE invoice ENABLE ROW LEVEL SECURITY;
ALTER TABLE invoice FORCE ROW LEVEL SECURITY;      -- applies to the table owner too
CREATE POLICY tenant_only ON invoice
  USING (tenant_id = current_setting('app.tenant_id')::uuid);
```

Set the value per transaction with `SELECT set_config('app.tenant_id', ?, true)`. The `true` keeps it local to the transaction; without it the value stays on the pooled connection and leaks into the next request. Superusers and roles with `BYPASSRLS` ignore policies, so the application must not connect as one.

| Isolation | Cost | Safety |
|---|---|---|
| Shared tables + tenant column | Lowest | One bug exposes data; add row-level security |
| Schema per tenant | Medium | Better; migrations multiply |
| Database per tenant | Highest | Strongest; own keys and backups |

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Buy or build identity | Quick, maintained; cost and lock-in | Full control; permanent security work |
| Roles in the token vs looked up | No extra call; stale until expiry | Current; latency and dependency |
| Central policy engine vs in code | Consistent and auditable; another critical system | Simple, close to the domain; rules scatter |
| 403 vs 404 for foreign objects | Easier to debug | Does not confirm that the object exists |
| Short vs long sessions | Less exposure | Less friction |

## 10. Anti-patterns

- **Checking permissions only in the user interface.** Hidden buttons do not protect APIs.
- **Checking the URL but not the object.**
- **Trusting `X-User-Id` from the client.** It is safe only if a gateway always overwrites it *and* nobody can bypass the gateway.
- **One `ADMIN` role for everything.**
- **Allow by default**, with a list of protected paths.
- **Shared accounts.** Nobody can be held responsible, and nobody can be removed.
- **Security questions** as account recovery.
- **Permissions that are only ever added.** Review them, and remove them when people change jobs.

## 11. Design Checklist

- [ ] Login is delegated to a proven identity provider
- [ ] MFA is available, and required for administrators; passkeys are preferred
- [ ] Recovery is as strong as login
- [ ] Login, reset and MFA endpoints are rate-limited
- [ ] Everything is denied unless a rule allows it
- [ ] Every endpoint that takes an ID checks ownership or tenant
- [ ] Identity comes only from verified credentials
- [ ] Code checks permissions, not role names
- [ ] Tenant isolation has a second barrier
- [ ] Decisions, especially denials and admin actions, go to the audit log
- [ ] Access is reviewed regularly and removed automatically when people leave

---

## 12. Interview Questions

1. **Authentication vs authorization?**
   Who you are, versus what you may do. The first happens once per session, the second on every request.

2. **401 or 403?**
   401 when there is no valid credential, 403 when the identity is known but not permitted.

3. **What is IDOR and how do you prevent it?**
   Reaching another user's object by changing an ID. Put ownership from the verified identity into the query, and test with two users.

4. **RBAC or ABAC?**
   Begin with roles plus ownership. Add attributes when rules depend on context. Use relationships for sharing and hierarchies.

5. **Why is SHA-256 wrong for passwords?**
   It is fast, so guessing is cheap. Use Argon2id or bcrypt with a cost tuned to roughly 100 ms or more.

6. **Why are passkeys phishing-resistant?**
   The signature covers the site's origin, and the private key never leaves the authenticator.

7. **Can the gateway do all authorization?**
   No. It does not know who owns which object, and it can be bypassed from inside.

8. **How do you isolate tenants in a shared database?**
   Tenant from the token, filter in every query, row-level security as a second barrier, and automated cross-tenant tests.

---

## 13. References

- NIST SP 800-63, *Digital Identity Guidelines*
- OWASP Cheat Sheets: *Authentication*, *Authorization*, *Password Storage*, *Session Management* (cheatsheetseries.owasp.org)
- OWASP API Security Top 10, *API1: Broken Object Level Authorization*
- W3C, *Web Authentication (WebAuthn)*
- Google, *Zanzibar: Google's Consistent, Global Authorization System* (USENIX ATC 2019)
- PostgreSQL documentation, *Row Security Policies*

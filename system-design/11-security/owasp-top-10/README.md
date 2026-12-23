# OWASP Top 10

> Status: DONE. Notes only, no runnable code.

## 1. Concept

The **OWASP Top 10** is a list of the most important risks for web applications, based on data from tested applications and a community survey. It is an awareness document, not a complete standard. For requirements you can verify, use **OWASP ASVS**.

The current edition is **2025**:

| # | Risk | In one sentence | Main defence |
|---|---|---|---|
| A01 | **Broken Access Control** (now includes SSRF) | Users reach data or functions they should not | Deny by default, check ownership |
| A02 | **Security Misconfiguration** | Unsafe defaults, open endpoints | Hardened templates, automation |
| A03 | **Software Supply Chain Failures** | A dependency or build tool is compromised | SBOM, scanning, pinned builds |
| A04 | **Cryptographic Failures** | Data unprotected or badly encrypted | TLS, proven libraries, KMS |
| A05 | **Injection** | Input is executed as code | Parameters, output encoding |
| A06 | **Insecure Design** | The concept itself is unsafe | Threat modelling, abuse cases |
| A07 | **Authentication Failures** | Weak login or sessions | MFA, proven provider, rate limits |
| A08 | **Software or Data Integrity Failures** | Unverified data or updates are trusted | Signatures, safe deserialization |
| A09 | **Security Logging and Alerting Failures** | Nobody notices the attack | Audit events and alerts |
| A10 | **Mishandling of Exceptional Conditions** | Errors leak data or fail open | Fail closed, central handling |

New compared with 2021: A03 widened from "vulnerable components" to the whole supply chain, A10 was added, and server-side request forgery moved into A01.

```mermaid
flowchart LR
    subgraph Design["Design time"]
        A06["A06 insecure design"]
    end
    subgraph Build["Build time"]
        A03["A03 supply chain"]
        A08["A08 integrity"]
    end
    subgraph Run["Request time"]
        A07["A07 authentication"] --> A01["A01 access control"] --> A05["A05 injection"] --> A04["A04 cryptography"] --> A10["A10 errors"]
    end
    subgraph Ops["Operation"]
        A02["A02 configuration"]
        A09["A09 logging, alerting"]
    end
    Design --> Build --> Run --> Ops
```

## 2. Why It Matters for an Architect

- **Most of these are design problems.** Access control, tenant isolation and safe failure cannot be scanned in at the end.
- **It is a shared language** with auditors, customers and penetration testers.
- **Platform decisions remove whole categories.** A hardened template fixes A02 for 40 teams at once.
- **Fixing late is expensive.** A missing tenant concept is a rewrite; a missing header is one line.

## 3. Scenario: A01 Broken Access Control

| Form | Example | Defence |
|---|---|---|
| Other user's object | `/orders/2` | Ownership in the query |
| Forgotten function check | `/api/admin/export` | `anyRequest().denyAll()` |
| **Mass assignment** | Client sends `"role": "ADMIN"` in a profile update | Bind to a DTO with only the editable fields |
| Tenant mix-up | Tenant ID from a header | Tenant from the token |
| Path traversal | `?file=../../etc/passwd` | Map IDs to files; never use input as a path |

```java
// Unsafe: every column can be set by the client
@PutMapping("/me") User update(@RequestBody User user) { return repository.save(user); }

// Safe: the request type lists exactly what may change
record ProfileUpdate(@NotBlank String displayName, @Email String email) {}
```

Details are in [Authentication and Authorization](../authentication-and-authorization) and [Spring Security](../spring-security).

## 4. Scenario: A05 Injection

The input is `x' or '1'='1`:

```java
// Unsafe: returned every row in the test database
db.sql("select id, customer_id, item from orders where item = '" + item + "'");

// Safe: returned nothing, because no item has that name
db.sql("select id, customer_id, item from orders where item = :item").param("item", item);
```

```mermaid
flowchart LR
    I["Input"] --> Q{"Mixed into the<br/>command text?"}
    Q -->|"yes"| BAD["Interpreter runs it<br/>as code"]
    Q -->|"no, separate parameter"| OK["Interpreter sees<br/>only a value"]
```

The principle is always the same: **keep code and data apart.**

| Target | Safe way |
|---|---|
| SQL, JPQL | Parameters. JPQL built by concatenation is just as unsafe |
| `ORDER BY`, table names | Cannot be parameters: map input to an allow-list |
| HTML (XSS) | Automatic escaping in the template engine or framework, plus a Content-Security-Policy |
| Operating system | Avoid the shell; `ProcessBuilder` with separate arguments |
| Logs | Structured logging, so line breaks cannot forge entries |
| Spring Expression Language | Never evaluate user input |
| LLM prompts | No complete defence exists: limit what the model's tools may do |

Validation is a useful second layer but no replacement: `O'Brien` is a valid name.

## 5. Scenario: SSRF Through a Webhook

Customers can register a URL that your server calls. An attacker enters `http://169.254.169.254/`, the cloud's metadata address, and your server fetches its own credentials.

```mermaid
flowchart LR
    AT["Attacker"] -->|"webhook URL"| S["Your service"]
    S -->|"intended"| P["Partner"]
    S -->|"SSRF"| M["Cloud metadata"]
    S -->|"SSRF"| D["Internal admin API"]
    FW["Egress proxy:<br/>allow-list"] -.->|"second barrier"| S
```

When the possible targets are known, use an allow-list:

```java
final class WebhookTargets {
    private static final Set<String> ALLOWED_HOSTS = Set.of("hooks.partner.example", "api.partner.example");

    static URI check(String input) {
        URI uri = URI.create(input);
        if (!"https".equals(uri.getScheme()) || uri.getUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)
                || uri.getHost() == null || !ALLOWED_HOSTS.contains(uri.getHost().toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("target not allowed");
        }
        return uri;
    }
}
```

If customers may enter **any** host, a check in Java alone is not enough. The name can resolve to a public address during the check and to an internal one during the call (**DNS rebinding**). Send such calls through an egress proxy that blocks internal ranges, do not follow redirects, and give the calling service no valuable identity.

## 6. Scenario: A03 The Dependency You Did Not Choose

A typical Boot service has a handful of direct dependencies and over a hundred transitive ones. Log4Shell (2021) showed the effect: teams did not know whether they even used the library.

```mermaid
flowchart LR
    SRC["Source"] --> DEP["Dependencies<br/>pinned, own proxy"] --> B["Build<br/>isolated, short-lived rights"] --> SB["SBOM + signature"] --> REG["Registry"] --> DEPLOY["Deploy<br/>verify signature"]
    SCAN["Vulnerability scan"] -.-> DEP
    SCAN -.->|"every day, also for<br/>running versions"| REG
```

| Measure | Java tool |
|---|---|
| Know what you ship (SBOM) | CycloneDX Maven or Gradle plugin; Boot can expose it at `/actuator/sbom` |
| Find known vulnerabilities | OWASP Dependency-Check, Trivy, Dependabot, Renovate |
| Consistent versions | Boot's dependency management; avoid overriding single versions |
| Protection from name confusion | Repository manager with reserved group IDs |
| Smaller attack surface | Remove unused dependencies; minimal base image |

Set a deadline by severity, for example critical and reachable within 48 hours. The ability to **release quickly** is the most important supply chain control.

## 7. Scenario: A08 and Deserialization

`ObjectInputStream.readObject()` on untrusted bytes can run code before you see the object. The same applies to JSON when the *input* names the Java class to create.

- Do not use Java serialization for external data. Use JSON with concrete target types.
- Do not enable Jackson's default typing for untrusted input. Use `@JsonTypeInfo` with names, not class names.
- If legacy code needs it, set an allow-list with `ObjectInputFilter`.
- Verify signatures on webhooks and downloads, and compare in constant time.

> **Code:** [`UrlSigner`](../../04-caching/cdn/src/main/java/com/sysdesign/cdn/UrlSigner.java) signs with HMAC and verifies with `MessageDigest.isEqual`, as you would for a webhook.

## 8. Scenario: A10 Failing Open

The fraud service times out. What happens to the payment?

```java
// Fails open: an attacker only has to overload the fraud service
try { return fraud.check(payment); } catch (Exception e) { return Result.OK; }

// Fails closed, with a business decision for small amounts
try {
    return fraud.check(payment);
} catch (FraudUnavailableException e) {
    return payment.amountCents() <= 2_000 ? Result.OK_REVIEW_LATER : Result.HOLD;
}
```

| Control | When unavailable |
|---|---|
| Authentication, authorization | **Always closed** |
| Fraud, risk checks | Decide with the business; limit the amount |
| Rate limiter | Often open, with a local limit and an alert |
| Recommendations | Open: not a security control |

Resilience fallbacks deserve the same review: a [circuit breaker](../../09-microservices-patterns/circuit-breaker-resilience4j) with a fallback of "allowed" is a security hole.

Errors must also not reveal internals. In Boot 4.2, `spring.web.error.include-stacktrace` and `include-message` default to `never`. Keep that, and return a correlation ID instead. See [REST API Design](../../02-networking-and-apis/rest-api-design) for RFC 9457 errors.

## 9. Scenario: A06 Safe Code, Unsafe Design

A shop offers "10 € for inviting a friend". The code has no bug. A script creates 50,000 accounts.

Ask for **abuse cases** next to user stories:

| User story | Abuse case | Design control |
|---|---|---|
| Invite a friend | Invite yourself 50,000 times | Pay after the friend's first purchase; limits |
| Reset password by e-mail | Find out who has an account | Same answer in both cases |
| Buy limited tickets | Bot buys everything | Queue, limit per payment method |
| Export my data | Export everything after an account theft | Step-up login, delay, notification |
| Apply voucher | Send two requests at once | Unique constraint, [idempotency](../../07-distributed-systems/idempotency) |

## 10. The Remaining Three

| Risk | What to do in a Java system |
|---|---|
| **A02 Misconfiguration** | One hardened service template; Actuator limited to what is needed; no default passwords; configuration checked in CI; the same settings in all environments |
| **A04 Cryptography** | TLS everywhere, encryption for sensitive fields, Argon2id or bcrypt for passwords, `SecureRandom`. See [Secrets Management](../secrets-management) |
| **A09 Logging and alerting** | Log logins, denials, permission changes and admin actions as structured events; never tokens or passwords; store them where the application cannot delete them; **alert** and practise the response |

Useful alerts: many 403s or 404s from one identity, logins for many accounts from one address, a new administrator, a sudden growth in exports.

## 11. Where Each Control Belongs in the Pipeline

```mermaid
flowchart LR
    D["Design<br/>threat model"] --> C["Commit<br/>secret scan"] --> B["Build<br/>SAST, dependencies, SBOM"] --> T["Test<br/>authorization tests, DAST"] --> R["Release<br/>signature"] --> P["Production<br/>alerts, daily rescans"]
```

| Tool type | Good at | Blind to |
|---|---|---|
| **SAST** (SpotBugs with FindSecBugs, Semgrep, CodeQL) | Injection patterns, weak crypto | Business rules |
| **SCA** (dependency scan) | Known vulnerabilities | Unknown ones |
| **DAST** (ZAP) | Misconfiguration, headers | Code that is never reached |
| **Your own tests** | **Access control** | What nobody thought of |
| **Penetration test** | Combined attacks, logic | Everything after the test date |

No scanner knows that Alice must not see Bob's order. That test is yours to write.

## 12. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Block the build vs warn | Problems are fixed; false alarms stop work | No friction; warnings are ignored. Block on new and critical ones |
| Allow-list vs deny-list | Safe by default; maintenance | Convenient; always incomplete |
| Fail closed vs open | Secure; hurts availability | Available; can be exploited |
| WAF vs fixing code | Quick shield; can be bypassed | Real solution; takes time. Use the WAF to buy time |
| Update at once vs wait | Short exposure; risk of breakage | Stable; known holes stay open |

## 13. Anti-patterns

- **"We passed the Top 10, so we are secure."** It is a minimum.
- **A penetration test as the only measure**, a week before launch.
- **A deny-list of dangerous characters.**
- **Catching all exceptions and continuing.**
- **Suppressing scanner findings without reason or expiry date.**
- **Logging everything and looking at nothing.**
- **Security as the job of one team** instead of part of the definition of done.

## 14. Design Checklist

- [ ] A threat model exists and is updated with the architecture
- [ ] Abuse cases are written for features with money or personal data
- [ ] Access control has automated tests with two users and two tenants
- [ ] All queries use parameters; dynamic identifiers use an allow-list
- [ ] Request DTOs contain only fields the client may set
- [ ] Outgoing calls to user-supplied addresses go through an egress control
- [ ] An SBOM exists for every release, and running versions are rescanned
- [ ] A critical patch can be in production within a day or two
- [ ] Security controls fail closed, or the exception is documented
- [ ] Error responses reveal no internals
- [ ] Security events cause alerts that someone answers

---

## 15. Interview Questions

1. **What is number one, and why is it hard?**
   Broken access control. The rules belong to the business domain, so neither frameworks nor scanners can find violations by themselves.

2. **How do you prevent SQL injection?**
   Parameterised queries. For parts that cannot be parameters, such as sort columns, use an allow-list.

3. **What is SSRF?**
   An attacker makes your server send requests to internal targets. Use allow-lists, an egress proxy and minimal identity for the calling service.

4. **What changed in 2025?**
   The supply chain category became broader, mishandling of exceptional conditions is new, and SSRF is now part of access control.

5. **How would you react to a new Log4Shell?**
   Use SBOMs to find affected services, mitigate at the edge or by configuration, patch in order of exposure, and check logs for exploitation.

6. **Fail open or fail closed?**
   Closed for authentication and authorization. For risk checks it is a business decision with limits.

7. **Does a WAF replace secure code?**
   No. It filters known patterns and buys time, but knows nothing about ownership or business logic.

8. **How do you bring this to 40 teams?**
   A hardened template, automated checks in the pipeline, a security contact in each team, and few but strictly enforced rules.

---

## 16. References

- OWASP, *Top 10:2025* ([top10.owasp.org/2025](https://top10.owasp.org/2025/))
- OWASP Application Security Verification Standard (ASVS)
- OWASP API Security Top 10
- OWASP Cheat Sheet Series: *Injection Prevention*, *Server-Side Request Forgery Prevention*, *Deserialization*, *Logging*
- Adam Shostack, *Threat Modeling: Designing for Security*
- SLSA, *Supply-chain Levels for Software Artifacts* (slsa.dev)

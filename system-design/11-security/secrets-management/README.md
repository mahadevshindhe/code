# Secrets Management

> Status: DONE. Notes only, no runnable code.

## 1. Concept

A **secret** is anything that grants access to whoever knows it: database passwords, API keys, private keys, tokens. Secrets management covers its whole life:

```mermaid
flowchart LR
    C["Create<br/>random, narrow rights"] --> S["Store<br/>encrypted"] --> D["Deliver<br/>to the right workload"] --> U["Use<br/>never log"] --> R["Rotate"] --> X["Revoke"]
    R --> S
    S -.-> A["Audit every read"]
```

| Level | Approach | Weakness |
|---|---|---|
| 0 | In code or Git | Everyone with the repository has it, forever |
| 1 | Environment variables set by hand | No audit, no rotation, visible in dumps |
| 2 | Central secrets manager, static secrets | Long-lived values still leak |
| 3 | **Dynamic, short-lived credentials** | Needs automation |
| 4 | **No secret:** workload identity | Not every system supports it |

Aim for the highest level each system allows. **The best secret is one that does not exist.**

## 2. Why It Matters for an Architect

- **Leaked credentials are one of the simplest ways in.** No exploit is needed.
- **Rotation must be designed in.** If a change needs downtime in eight services, nobody will do it.
- **The secrets manager becomes critical infrastructure.** Its failure must not stop running services.
- **Auditors ask** who can read the production password, and who did.

## 3. Scenario: The First Secret

An application needs a password to open the vault that holds its passwords. This is the **secret zero** problem. The platform solves it by vouching for the workload:

```mermaid
sequenceDiagram
    participant P as Pod
    participant K as Kubernetes
    participant V as Secrets manager
    participant D as Database
    K->>P: short-lived signed service account token
    P->>V: login with that token
    V->>K: is it genuine? which service account?
    K-->>V: yes, orders in namespace shop
    V-->>P: secrets allowed for this role only
    P->>D: connect
```

Cloud platforms offer the same: IAM roles for workloads (AWS), managed identities (Azure), workload identity (Google Cloud). For cloud storage, queues and often databases, no stored secret is needed at all. CI pipelines can use OIDC federation instead of permanent cloud keys.

## 4. Delivering Secrets to a Java Service

| Way | Advantages | Disadvantages |
|---|---|---|
| Environment variable | Simple | Visible in process details and crash reports; no change without restart |
| **Mounted file** | Can be updated while running; file permissions | Reload logic needed |
| Direct API call | Dynamic secrets, leases | Couples the application to the product |
| Sidecar or operator | Application stays unaware | More moving parts |

A good default is a **mounted file**. Spring Boot reads a directory in which each file name is a property name:

```yaml
spring:
  config.import: "optional:configtree:/etc/secrets/"
```

```
/etc/secrets/shop/db/password      →  shop.db.password
```

`optional:` is useful for local development. In production leave it out, so that a missing mount fails at startup.

A Kubernetes `Secret` is only **Base64-encoded**, not encrypted. Enable encryption at rest for etcd, restrict access with RBAC, and remember that anyone who may create pods in a namespace can mount its secrets. External Secrets Operator or the Secrets Store CSI driver can fetch values from a real secrets manager.

HashiCorp Vault can be used directly through Spring Cloud Vault, with `spring.config.import: vault://`.

## 5. Scenario: A Secret in Git

A developer pushes a cloud key and deletes it in the next commit. It is still in the history, in every clone, and probably already found by a scanner.

```mermaid
flowchart LR
    L["Secret found"] --> R["1. Revoke or rotate<br/>immediately"] --> I["2. Check audit logs:<br/>was it used?"] --> S["3. Search for copies:<br/>logs, images, tickets"] --> H["4. Clean history<br/>if worthwhile"] --> P["5. Prevent: pre-commit<br/>and CI scanning"]
```

**Rotate first.** Rewriting history does not undo a leak. Also check places other than Git: container image layers, CI logs, chat, heap dumps, wiki pages.

## 6. Scenario: Rotation Without Downtime

Changing a password in place breaks every instance that still uses the old one. Use **two credentials** that overlap:

```mermaid
sequenceDiagram
    participant M as Secrets manager
    participant D as Database
    participant A as App instances
    Note over D: user app_a active
    M->>D: create or reset app_b with new password
    M->>M: publish app_b as current
    A->>M: pick up the new value
    A->>D: new connections as app_b
    Note over A: old connections as app_a<br/>end with max-lifetime
    M->>D: disable app_a after the overlap
```

The connection pool must cooperate. HikariCP keeps connections until `max-lifetime` (30 minutes by default), so the overlap has to be longer than that plus the time for all instances to pick up the new value.

| Secret | Overlap technique |
|---|---|
| Database password | Two users, alternating |
| API key | Provider allows two active keys |
| Signing key | Publish the new public key first; see [key rotation](../oauth2-oidc-jwt#5-scenario-keys-and-rotation) |
| TLS certificate | Reload while running; short-lived certificates |
| Encryption key | New version encrypts, old versions still decrypt |

**Dynamic credentials** go further: Vault can create a database user per instance that expires after, say, an hour. A leaked one is soon worthless, and the audit log shows which instance it belonged to.

Boot can reload certificates from files:

```yaml
spring:
  ssl:
    bundle:
      pem:
        server:
          reload-on-update: true
          keystore:
            certificate: /etc/tls/tls.crt
            private-key: /etc/tls/tls.key
server:
  ssl:
    bundle: server
```

## 7. Scenario: Encrypting Fields with a KMS

You must store IBANs encrypted. Sending each value to a **key management service (KMS)** is slow, and keeping the key beside the data is pointless. **Envelope encryption** solves both:

```mermaid
flowchart LR
    KEK["Key encryption key<br/>never leaves the KMS"] -->|"wraps"| DEK["Data key"]
    DEK -->|"encrypts locally"| DATA["IBAN"]
    DEK -.->|"stored only wrapped"| DB[("Database:<br/>ciphertext + wrapped key")]
    DATA --> DB
```

Rotating the KMS key means wrapping small data keys again, not re-encrypting terabytes. Deleting one tenant's key makes all of that tenant's data unreadable, backups included (**crypto-shredding**).

For the local step, use authenticated encryption such as AES-GCM:

```java
final class FieldCipher {
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Returns iv + ciphertext + tag. The context (for example the row id) must match on decrypt. */
    static byte[] encrypt(SecretKey key, byte[] plain, byte[] context) throws GeneralSecurityException {
        byte[] iv = new byte[IV_BYTES];
        RANDOM.nextBytes(iv);                                   // never reuse an IV with the same key
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(context);
        byte[] sealed = cipher.doFinal(plain);
        return ByteBuffer.allocate(iv.length + sealed.length).put(iv).put(sealed).array();
    }

    static byte[] decrypt(SecretKey key, byte[] message, byte[] context) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, message, 0, IV_BYTES));
        cipher.updateAAD(context);
        return cipher.doFinal(message, IV_BYTES, message.length - IV_BYTES);   // throws if changed
    }
}
```

The *context* stops someone with database access from copying Alice's encrypted IBAN into Bob's row: tests confirmed that a changed byte or another row ID throws `AEADBadTagException`. In a real system, prefer a library such as Google Tink or your cloud's encryption SDK, which also handles key versions.

**What encryption does and does not cover:**

| Encryption | Protects against | Not against |
|---|---|---|
| Disk or database file | Stolen disks and backups | SQL injection, a curious administrator |
| Field level, in the application | Database dumps, administrators | A compromised application |
| TLS | Listening on the network | Anything at either end |

You also lose search and sorting on encrypted fields. An exact match is possible with a separate keyed hash (HMAC).

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Cloud secrets manager vs Vault | No operations; tied to one cloud | Multi-cloud, dynamic secrets; you run a critical system |
| Read at startup vs per use | Survives an outage; stale after rotation | Always current; hard dependency |
| Static vs dynamic credentials | Simple, works everywhere | Tiny exposure window; needs automation |
| Application vs database encryption | Strongest; no search | Transparent; narrower protection |
| Short vs long rotation interval | Less exposure | Fewer moving parts. Automate, then shorten |

## 9. Anti-patterns

- **Encrypted secrets in Git with the key next to them.**
- **The same password in all environments.**
- **One database user shared by ten services.** You cannot rotate it or tell who did what.
- **Secrets in Dockerfile `ARG` or `ENV`.** They remain in the image.
- **Logging configuration, headers or full requests.**
- **Secrets as command-line arguments.** Other processes can see them.
- **Printing records with secrets.** A record's `toString()` contains all fields, so override it.
- **Hard-coded fallback:** `${DB_PASSWORD:admin123}`.
- **AES in ECB mode, a fixed IV, or your own algorithm.**
- **`java.util.Random` for tokens.** Use `SecureRandom`.

## 10. Design Checklist

- [ ] An inventory lists each secret, its owner, users and rotation interval
- [ ] Workload identity is used wherever it is supported
- [ ] No secret in code, images, CI variables in plain text, or logs
- [ ] Each service has its own credentials with minimal rights
- [ ] Rotation is automatic and practised in production
- [ ] Emergency revocation takes minutes and is documented
- [ ] Services keep running through a short secrets manager outage
- [ ] Every read is audited, and unusual access raises an alert
- [ ] Repositories, images and logs are scanned
- [ ] Actuator `env` and `heapdump` are not exposed
- [ ] Encryption keys are managed by a KMS and separate from the data

---

## 11. Interview Questions

1. **What is wrong with environment variables?**
   They are easily exposed in process details, crash reports and child processes, and change only with a restart. Acceptable for small systems, but files or workload identity are better.

2. **What is the secret zero problem?**
   You need a credential to fetch credentials. Platform identity, such as a signed service account token, solves it.

3. **How do you rotate a database password without downtime?**
   Alternate between two users, publish the new one, wait until old connections have expired, then disable the old one.

4. **A key was pushed to Git. What first?**
   Revoke it. Then check for misuse, find copies, and add scanning.

5. **Are Kubernetes Secrets secure?**
   Not by default. They are Base64, so you need encryption at rest, strict RBAC and preferably an external manager.

6. **What is envelope encryption?**
   Data is encrypted with a data key, and that key with a master key inside the KMS. It is fast, and rotating the master key is cheap.

7. **Why AES-GCM and not AES-CBC?**
   GCM also detects changes. The IV must never repeat with the same key.

8. **What if Vault is down?**
   Running services continue with cached credentials until the leases expire. New instances cannot start, so run it highly available and choose lease times accordingly.

---

## 12. References

- OWASP Cheat Sheets: *Secrets Management*, *Cryptographic Storage*, *Key Management*
- HashiCorp Vault documentation, *Database Secrets Engine* and *Kubernetes Auth* (developer.hashicorp.com)
- Spring Boot reference, *Configuration Trees* and *SSL* (docs.spring.io)
- Kubernetes documentation, *Good practices for Kubernetes Secrets*
- NIST SP 800-57, *Recommendation for Key Management*
- Google Tink (developers.google.com/tink)

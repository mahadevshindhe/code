# Zero Trust

> Status: DONE. Notes only, no runnable code.

## 1. Concept

**Zero trust** means that network location gives no privileges. Each request is authenticated, authorized and encrypted, whether it comes from the internet or from the next pod.

| | Perimeter model | Zero trust |
|---|---|---|
| Assumption | Inside is safe | An attacker may already be inside |
| Trust based on | IP address, VPN | Verified identity, device, context |
| Access | To the network | To one application or operation |
| Duration | Until logout | Short, checked again |
| One stolen laptop | Reaches everything | Reaches little |

```mermaid
flowchart TB
    subgraph P["Perimeter"]
        A1["Attacker"] -->|"one weak server"| W1["Web"] --> O1["Orders"] --> PAY1["Payments"]
        W1 --> HR1["HR system"]
    end
    subgraph Z["Zero trust"]
        A2["Attacker"] -->|"one weak server"| W2["Web"]
        W2 -->|"allowed: read orders"| O2["Orders"]
        W2 -.-x PAY2["Payments"]
        W2 -.-x HR2["HR system"]
    end
```

Three principles: **verify explicitly**, **least privilege**, **assume breach**.

It is an architecture, not a product. NIST SP 800-207 describes a **policy decision point** that decides and **policy enforcement points** close to each resource:

```mermaid
flowchart LR
    S["Subject<br/>user, service, device"] --> PEP["Enforcement point<br/>gateway, sidecar, filter"] --> R["Resource"]
    PEP <-->|"allow?"| PDP["Decision point"]
    ID["Identity"] --> PDP
    DEV["Device state"] --> PDP
    CTX["Context, risk signals"] --> PDP
```

## 2. Why It Matters for an Architect

- **There is hardly a perimeter left:** cloud, SaaS, remote work and partners.
- **Most of the damage comes after the first intrusion**, through lateral movement. Zero trust limits the **blast radius**.
- **It affects every service contract.** Each call needs an identity, a policy and an owner.
- **It costs money and latency.** You decide what to protect first.

## 3. Scenario: "It Is Internal, So It Needs No Login"

An internal endpoint `POST /internal/refunds` has no authentication. A vulnerable image converter in the same cluster is taken over, and it can now issue refunds.

| Layer | Question | Technology |
|---|---|---|
| Network | May these two talk at all? | Kubernetes `NetworkPolicy`, security groups |
| Service identity | Which workload is calling? | mTLS, SPIFFE, workload tokens |
| Service permission | May Orders call this operation? | Mesh policy or application rule |
| User permission | May this *user* do this? | Access token, object-level check |
| Data | May this service read this table? | Own database user, minimal rights |

```mermaid
sequenceDiagram
    participant C as Image converter (compromised)
    participant O as Orders
    participant P as Payments
    C-xP: blocked by network policy
    O->>P: mTLS as orders + token for the user
    P->>P: certificate valid? orders allowed?
    P->>P: token valid, for me? user may refund?
    P-->>O: 200
```

No single layer has to be perfect. The attacker needs to defeat all of them.

## 4. Scenario: Giving Services an Identity

| Method | Strength | Comment |
|---|---|---|
| IP address | Weak | Pods change addresses; shared behind NAT |
| Shared API key | Weak | Copied, rarely changed |
| **mTLS certificate** | Strong | Private key stays with the workload; needs automated certificates |
| **Signed workload token** | Strong | Short-lived; can be stolen in transit without TLS |

**SPIFFE** standardises names such as `spiffe://example.com/ns/shop/sa/orders`, and SPIRE or a service mesh issues certificates that live for hours. Automation makes this possible: certificates renewed by hand cause outages.

In a mesh, [mTLS and call rules](../../09-microservices-patterns/service-mesh#4-scenario-mtls-and-authorisation) are configuration, and no application code changes. Without a mesh, Spring Boot can require client certificates:

```yaml
server:
  ssl:
    bundle: server
    client-auth: need                    # reject clients without a trusted certificate
spring:
  ssl:
    bundle:
      pem:
        server:
          reload-on-update: true
          keystore:
            certificate: /etc/tls/tls.crt
            private-key: /etc/tls/tls.key
          truststore:
            certificate: /etc/tls/ca.crt
```

> **mTLS is authentication, not authorization.** It proves that Orders is calling. With a shared internal CA, *every* workload has a valid certificate, so you still need a rule about who may call what.

> **Code:** [`TlsLab`](../../02-networking-and-apis/http-https-tls/src/main/java/com/sysdesign/http/tls/TlsLab.java) runs a real mTLS server; `startServer(context, true)` rejects clients without a certificate. The background is in [HTTP / HTTPS / TLS](../../02-networking-and-apis/http-https-tls#7-scenario-tls-trust-hostname-verification-and-mtls).

## 5. Scenario: Closing the Network First

By default, every pod in Kubernetes can reach every other. Start by denying incoming traffic, then allow known paths:

```yaml
apiVersion: networking.k8s.io/v1
kind: NetworkPolicy
metadata: { name: default-deny, namespace: shop }
spec:
  podSelector: {}
  policyTypes: [Ingress]
---
apiVersion: networking.k8s.io/v1
kind: NetworkPolicy
metadata: { name: payments-from-orders, namespace: shop }
spec:
  podSelector: { matchLabels: { app: payments } }
  policyTypes: [Ingress]
  ingress:
    - from:
        - podSelector: { matchLabels: { app: orders } }
      ports: [{ protocol: TCP, port: 8080 }]
```

Policies work only if the cluster's network plugin enforces them; otherwise they are accepted and silently ignored. Test with a connection that must fail.

**Outgoing** traffic deserves the same care: it stops data theft and [SSRF](../owasp-top-10#5-scenario-ssrf-through-a-webhook). Remember to allow DNS.

## 6. Scenario: Carrying the User Through the Chain

Payments needs to know both the calling service *and* the user.

```mermaid
flowchart LR
    B["BFF"] -->|"mTLS: bff<br/>token: alice, aud orders"| O["Orders"]
    O -->|"exchange"| I["Identity provider"]
    I -->|"alice, aud payments,<br/>narrow scope"| O
    O -->|"mTLS: orders<br/>token: alice, aud payments"| P["Payments"]
```

Without the user, Orders is a **confused deputy**: anyone who can trick it uses *its* broad rights. Token exchange is compared with the alternatives in [OAuth2 / OIDC / JWT](../oauth2-oidc-jwt#8-scenario-identity-across-services).

For [messages](../../06-messaging-and-streaming/event-driven-architecture), access tokens would expire in the queue. Authenticate the producer at the broker, restrict it with topic permissions, and send the user ID as data for audit.

## 7. Scenario: Human Access

| Old | Zero trust |
|---|---|
| VPN into the whole network | Access proxy per application, with SSO, MFA and device check |
| Permanent production rights | **Just-in-time** access: requested, approved, limited to an hour, recorded |
| Shared SSH keys and jump host | Short-lived certificates for each person |
| Administrator password in the wiki | **Break-glass** account: sealed, alarmed, tested |

Pipelines count as users too. A CI system that may deploy everything is the most valuable target in the company.

## 8. A Migration in Steps

Do not begin by buying a product or switching on strict mTLS everywhere.

```mermaid
flowchart LR
    S1["1. Inventory<br/>data, services, flows"] --> S2["2. Human access<br/>SSO, MFA"] --> S3["3. Identity for<br/>every workload"] --> S4["4. Encrypt<br/>mTLS permissive, then strict"] --> S5["5. Rules<br/>observe, then enforce"] --> S6["6. Improve<br/>JIT, device, signals"]
```

- **Protect the most valuable data first**, such as payments and personal data.
- **Observe before enforcing.** Log what *would* be blocked, for at least one full business cycle including month-end jobs.
- **Measure progress:** share of calls with an authenticated identity, number of permanent admin rights, average credential lifetime.

## 9. What It Costs

| Cost | Order of magnitude | How to reduce it |
|---|---|---|
| mTLS handshake | One extra round trip or so, plus CPU, per *connection* | Reuse connections |
| Encryption of data | Usually small on modern CPUs | |
| JWT validation | Well below a millisecond | Cached keys |
| Sidecar proxy | Often around a millisecond per hop; memory per pod | Sidecarless mesh, or library |
| Remote policy decision | A network call | Local agent, cache allow decisions briefly |
| People | **The largest part** | Templates, automation |

Measure these in your own system.

> **Code:** [`ConnectionReuse`](../../02-networking-and-apis/http-https-tls/src/main/java/com/sysdesign/http/reuse/ConnectionReuse.java) compares new and reused connections.

## 10. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Mesh vs application code | Uniform, language-neutral; operational weight | No new platform; repeated per service |
| Central vs local decisions | One truth; latency, availability risk | Fast, robust; policies can be out of date |
| Decision point fails: closed vs open | Secure; outage for everyone | Available; unprotected. Prefer cached decisions |
| Strict vs gradual introduction | Quick result; breaks unknown flows | Safe; long mixed period |
| Fine vs coarse policies | Minimal rights; many rules | Easy to manage; larger blast radius |

## 11. Anti-patterns

- **"We have mTLS, so we have zero trust."** Encryption without rules.
- **Trusting headers such as `X-User-Id`** from any internal caller.
- **Permissive mode forever.**
- **One service account for all workloads** in a namespace.
- **A gateway as the only check.** See [API Gateway](../../09-microservices-patterns/api-gateway-and-bff).
- **Certificates renewed by hand.**
- **Forgetting CI, backups, monitoring and admin tools.** They often have the widest access.
- **Security so inconvenient that people work around it.**

## 12. Java / Platform Toolkit

| Need | Tool |
|---|---|
| Validate the user token in each service | [Spring Security](../spring-security) resource server |
| mTLS without a mesh | Boot SSL bundles, `server.ssl.client-auth: need` |
| mTLS and call rules with a mesh | Istio, Linkerd |
| Workload identity | SPIFFE / SPIRE, Kubernetes service accounts, cloud IAM |
| Certificate automation | cert-manager |
| Policies as code | Open Policy Agent, Cedar, Kyverno (admission) |
| Short-lived credentials | [Secrets Management](../secrets-management) |

## 13. Design Checklist

- [ ] The most valuable data and the paths to it are known
- [ ] Every service has its own identity, issued automatically
- [ ] All internal traffic is encrypted, in strict mode
- [ ] Network traffic is denied by default, and this is tested
- [ ] Rules say which service may call which operation
- [ ] Every service validates the user token itself, including the audience
- [ ] Each service has its own database user with minimal rights
- [ ] Outgoing traffic is restricted
- [ ] Production access for people is temporary and recorded
- [ ] Behaviour is defined for a failure of identity or policy services
- [ ] A test answers: "if this service is taken over, what can it reach?"

---

## 14. Interview Questions

1. **What is zero trust in one sentence?**
   Network location gives no trust: each access is verified explicitly, with minimal rights, assuming a breach has already happened.

2. **Is mTLS enough?**
   No. It proves the service's identity and encrypts traffic. You still need rules for services and authorization for users.

3. **Do we still need firewalls?**
   Yes, as one layer among several. They reduce the attack surface but no longer decide trust.

4. **What is lateral movement?**
   Going from one compromised system to the next. Segmentation, separate identities and least privilege make it difficult.

5. **What is a confused deputy?**
   A service with broad rights that is tricked into using them for someone else. Pass on the user's identity and check both.

6. **How would you introduce it in a company with 100 services?**
   Inventory, then SSO and MFA, workload identity, permissive then strict mTLS, observed then enforced rules, starting with the most valuable data.

7. **What does it cost at runtime?**
   Handshakes, token checks and perhaps a proxy hop, usually a few milliseconds with reused connections. Organisation is the larger cost.

8. **What if the policy service fails?**
   Decide in advance: normally cached decisions for a short time, then deny.

---

## 15. References

- NIST SP 800-207, *Zero Trust Architecture* (2020)
- Google, *BeyondCorp* papers, and *BeyondProd* (cloud.google.com)
- Evan Gilman and Doug Barth, *Zero Trust Networks* (O'Reilly)
- CISA, *Zero Trust Maturity Model*
- SPIFFE and SPIRE documentation (spiffe.io)
- Kubernetes documentation, *Network Policies*

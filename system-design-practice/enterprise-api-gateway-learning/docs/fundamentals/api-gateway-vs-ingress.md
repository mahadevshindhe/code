# API Gateway vs Kubernetes Ingress

## 1. What is the concept?

Kubernetes **Ingress** is an API resource describing HTTP host/path routing into a cluster, implemented by a controller. An API gateway is a runtime with consumer-level policy. Many gateways ship a controller, so one product can fill both roles. The newer **Gateway API** resources split infrastructure ownership (`Gateway`) from application routing (`HTTPRoute`).

## 2. Why is it required?

Platform teams otherwise deploy an ingress controller and later a second gateway behind it without deciding which layer owns TLS, authentication and rewriting.

## 3. Business problem it solves

Clear ownership shortens onboarding: application teams own routes, the platform owns listeners and certificates, and security owns authentication policy.

## 4. Architecture and design

| Concern | Ingress | Gateway API | API gateway product |
|---|---|---|---|
| Specification | Stable, minimal, feature-frozen | Actively developed, role-oriented | Vendor-specific |
| Traffic splitting | Annotations only | Weighted `backendRefs` | Native |
| Consumer identity | Not modelled | Not modelled as consumers | Native in Kong and APISIX |
| Portability | Core rules only | Better for core features | Low |

Typical options: controller only; gateway acting as the controller; or a controller at the cluster edge with a gateway inside it.

## 5. How it works internally

The controller watches the Kubernetes API, translates resources to proxy configuration and pushes it to the data plane. Pod endpoints come from EndpointSlices, so controllers often bypass the Service virtual IP and balance to pods directly. Configuration is eventually consistent: a pod can receive traffic briefly after it starts terminating, which is why a `preStop` delay and graceful shutdown matter.

## 6. Real-world enterprise example

A bank ran a shared ingress controller with 300 Ingress objects relying on controller-specific annotations. Replacing the controller became a year-long project. For new services they standardised on Gateway API for routing and kept authentication in a dedicated gateway.

## 7. Architecture diagram

```mermaid
flowchart LR
  U["Client"] --> LB["Cloud LB"]
  subgraph K8s["Kubernetes cluster"]
    LB --> GC["Gateway data plane"]
    CT["Controller"] -->|"config"| GC
    API["Kubernetes API<br/>Ingress / HTTPRoute / EndpointSlice"] -->|"watch"| CT
    GC --> P1["Order pod 1"]
    GC --> P2["Order pod 2"]
  end
```

## 8. Advantages and disadvantages

**Advantages**

- Declarative routing lives with the application manifests
- Gateway-as-controller removes a hop

**Disadvantages**

- Annotations lock you to one controller
- Cluster-scoped gateways struggle with multi-cluster and VM-based services

## 9. Design considerations

- Decide whether the gateway lives inside or outside the cluster; hybrid estates usually want it outside.
- Prefer Gateway API over new annotation-heavy Ingress resources.
- Limit who can claim a hostname, otherwise one namespace can hijack another's route.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Annotations as an architecture | Portability disappears; keep Ingress to host and path |
| Double gateway with double authentication | Added latency and conflicting errors; assign authentication to one layer |
| Assuming Ingress gives API management | It has no consumer, plan or key concept |

## 11. When to use and when not to use

**Good fit**

- Ingress or Gateway API alone suits internal web apps in one cluster
- Add a gateway for partners, quotas or non-Kubernetes backends

**Poor fit or caution**

- Do not add a second layer because "enterprise needs a gateway"
- Do not start new designs on complex Ingress annotations

## 12. Related practical labs

- [Lab 07 – Traefik Proxy](../../labs/07-traefik-api-gateway/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **How does Gateway API improve on Ingress?**<br/>Role separation, typed traffic features such as weights and header matching, and less reliance on annotations.
2. **Would you put the gateway inside the cluster?**<br/>Yes if all backends are there; outside if it fronts several clusters or VMs.
3. **Why do deployments cause brief 502s?**<br/>Endpoint removal is asynchronous; use graceful shutdown with a pre-stop delay.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)

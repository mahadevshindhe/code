# Kubernetes

> Status: DONE. Notes only, no runnable code.

## 1. Concept

You describe a **desired state**. Controllers compare it with reality, again and again, and correct the difference. That loop is the whole idea of Kubernetes.

```mermaid
flowchart LR
    U["kubectl or GitOps"] --> API["API server"] --> E[("etcd<br/>desired state")]
    API <--> CM["Controllers<br/>compare and correct"]
    API <--> S["Scheduler<br/>chooses a node"]
    API <--> K1["Kubelet<br/>node 1"]
    API <--> K2["Kubelet<br/>node 2"]
    K1 --> P1["Pods"]
    K2 --> P2["Pods"]
```

| Object | Purpose |
|---|---|
| **Pod** | One or more containers that are placed together; disposable |
| **Deployment** | Keeps N identical pods running, replaces them step by step |
| **StatefulSet** | Pods with a fixed name and own storage |
| **Job / CronJob** | Work that ends |
| **Service** | Stable address for changing pods |
| **Ingress / Gateway API** | HTTP access from outside |
| **ConfigMap / Secret** | Configuration as files or variables |
| **Namespace** | Separates teams, rights and quotas |

If the control plane fails, running pods continue. You merely cannot change anything.

## 2. Why It Matters for an Architect

- **It standardises operation**, on any cloud or on-premises.
- **It moves pods whenever it wants.** Services must be stateless, start by themselves and stop cleanly.
- **It costs people.** Upgrades, networking and security need a team. For five services, a simpler platform is often the better choice.
- **Bad settings are expensive in two ways:** too small causes failures, too large wastes money.

## 3. A Production Deployment

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: orders
  labels: { app: orders }
spec:
  revisionHistoryLimit: 5
  strategy:
    rollingUpdate: { maxSurge: 1, maxUnavailable: 0 }     # never below the wanted capacity
  selector:
    matchLabels: { app: orders }
  template:
    metadata:
      labels: { app: orders }
    spec:
      serviceAccountName: orders
      automountServiceAccountToken: false
      terminationGracePeriodSeconds: 45
      securityContext:
        runAsNonRoot: true
        runAsUser: 10001
        seccompProfile: { type: RuntimeDefault }
      topologySpreadConstraints:                          # spread over zones
        - maxSkew: 1
          topologyKey: topology.kubernetes.io/zone
          whenUnsatisfiable: ScheduleAnyway
          labelSelector:
            matchLabels: { app: orders }
      containers:
        - name: orders
          image: registry.example.com/orders:1.8.3
          ports: [{ containerPort: 8080 }]
          resources:
            requests: { cpu: "1", memory: 1Gi }
            limits: { memory: 1Gi }
          securityContext:
            allowPrivilegeEscalation: false
            readOnlyRootFilesystem: true
            capabilities: { drop: [ALL] }
          startupProbe:
            httpGet: { path: /livez, port: 8080 }
            periodSeconds: 5
            failureThreshold: 30
          livenessProbe:
            httpGet: { path: /livez, port: 8080 }
            periodSeconds: 10
          readinessProbe:
            httpGet: { path: /readyz, port: 8080 }
            periodSeconds: 5
          lifecycle:
            preStop:
              sleep: { seconds: 10 }
          volumeMounts:
            - { name: tmp, mountPath: /tmp }              # Tomcat needs a writable directory
      volumes:
        - { name: tmp, emptyDir: {} }
```

There is no `replicas` field because the autoscaler controls it. If both set the number, each deployment throws you back to the value in Git.

The probes and the shutdown sequence are explained in [Spring Boot Production Readiness](../../10-java-platform-at-scale/spring-boot-production-readiness).

## 4. Scenario: CPU and Memory for a JVM

| | Request | Limit |
|---|---|---|
| Meaning | Reserved; used for placement | Maximum |
| Memory exceeded | | Container is killed (`OOMKilled`) |
| CPU exceeded | | Container is **throttled**, not killed |

**Throttling** is the invisible problem. With a limit of one CPU, a container gets 100 ms of CPU time per 100 ms period. If 8 threads (requests, GC, JIT) work at the same time, this is used up after 12.5 ms, and *everything* stands still for 87.5 ms. The average CPU use looks harmless while p99 is terrible.

```mermaid
flowchart LR
    A["Period starts<br/>quota 100 ms"] --> B["8 threads run<br/>for 12.5 ms"] --> C["Quota empty:<br/>87.5 ms pause"] --> A
```

| Recommendation | Reason |
|---|---|
| Memory request = limit | Memory cannot be taken back; no surprises |
| Set a CPU request from measurements | Used for placement and for a fair share |
| Often no CPU limit for latency-critical services | Uses free CPU. With untrusted tenants, set one |
| At least 1 CPU, better 2, for JVM services | JIT and GC need it, particularly at start |
| Watch `container_cpu_cfs_throttled_periods_total` | Makes the problem visible |

Set the number of CPUs the JVM sees with `-XX:ActiveProcessorCount` if there is no limit and the node is large. Otherwise the JVM creates GC threads for 64 cores.

## 5. Scenario: Scaling at the Right Moment

```yaml
apiVersion: policy/v1
kind: PodDisruptionBudget
metadata: { name: orders }
spec:
  maxUnavailable: 1
  selector:
    matchLabels: { app: orders }
---
apiVersion: autoscaling/v2
kind: HorizontalPodAutoscaler
metadata: { name: orders }
spec:
  scaleTargetRef: { apiVersion: apps/v1, kind: Deployment, name: orders }
  minReplicas: 3
  maxReplicas: 12
  metrics:
    - type: Resource
      resource:
        name: cpu
        target: { type: Utilization, averageUtilization: 60 }
  behavior:
    scaleDown:
      stabilizationWindowSeconds: 300                     # do not shrink after every short dip
```

```
desired = ceil(current × measured / target)      4 pods at 90 % with a target of 60 %:  ceil(4 × 90 / 60) = 6
```

```mermaid
flowchart LR
    T["Load rises"] --> M["Metric rises<br/>15 to 60 s"] --> H["HPA decides"] --> N{"Room on<br/>a node?"}
    N -->|yes| P["Pod starts<br/>JVM warm-up"]
    N -->|no| A["New node<br/>1 to 3 min"] --> P
    P --> R["Ready"]
```

From rising load to help, **minutes** can pass. That is why the target is 60 % and not 90 %: the reserve bridges this time.

- **CPU is the wrong metric** for services that wait. Use requests per pod, or for consumers the queue length or lag (**KEDA**).
- More consumers than partitions do not help with [Kafka](../../06-messaging-and-streaming/kafka).
- More pods mean more **database connections**: 12 pods × 20 = 240. Check this against the database limit *before* you set `maxReplicas`.
- For known peaks, scale by schedule beforehand.

> **Code:** [`TargetTrackingAutoscaler`](../../01-fundamentals/scalability/src/main/java/com/sysdesign/scalability/autoscaling/TargetTrackingAutoscaler.java) implements this rule with waiting times.

## 6. Scenario: A Node Is Drained at 3 a.m.

During a cluster upgrade, nodes are emptied one after another. All three pods of a service were on the same node.

| Protection | Against |
|---|---|
| `topologySpreadConstraints` | All pods in one zone or on one node |
| `PodDisruptionBudget` | Too many voluntary evictions at once |
| At least 3 replicas in 3 zones | Loss of a zone |
| Graceful shutdown | Lost requests |
| Priority classes | Batch jobs displacing important services |

A PodDisruptionBudget applies only to **voluntary** disruptions, not to crashes. If it allows none at all (`maxUnavailable: 0`, or one replica with `minAvailable: 1`), it blocks every upgrade.

`ScheduleAnyway` prefers spreading. `DoNotSchedule` enforces it, and then pods may stay `Pending` when a zone fails.

## 7. How a Request Reaches a Pod

```mermaid
flowchart LR
    C["Client"] --> LB["Cloud load balancer"] --> GW["Gateway or Ingress<br/>TLS, routes"] --> SVC["Service"] --> P1["Pod 1, ready"]
    SVC --> P2["Pod 2, ready"]
    SVC -.-x P3["Pod 3, not ready"]
```

A **Service** balances *connections*, not requests. With HTTP/2 or [gRPC](../../02-networking-and-apis/grpc), one long connection sends everything to the same pod. Solutions: client-side balancing with a headless service, or a [mesh](../../09-microservices-patterns/service-mesh).

The JVM caches DNS answers. That matters for headless services and failover; see [DNS](../../02-networking-and-apis/dns) and [Service Discovery](../../03-load-balancing-and-proxies/service-discovery).

For new installations, prefer the **Gateway API**. It is the successor to Ingress and separates the platform team's responsibilities from those of application teams.

## 8. Scenario: Should the Database Run in Kubernetes?

| | Managed service | Operator in the cluster | Own StatefulSet |
|---|---|---|---|
| Failover, backup, upgrades | Provider | Operator, you check | **You** |
| Knowledge required | Low | High | Very high |
| Suitable for | Most | Platform teams, no cloud service available | Tests |

A StatefulSet gives stable names and volumes. It knows **nothing** about replication, quorum or backups.

## 9. Debugging in Order

| Status | Probable cause | First command |
|---|---|---|
| `Pending` | No room, constraint cannot be met | `kubectl describe pod` |
| `ImagePullBackOff` | Wrong name or missing rights | `kubectl describe pod` |
| `CrashLoopBackOff` | Application ends at start | `kubectl logs --previous` |
| `OOMKilled` | Memory limit exceeded | `kubectl describe pod`, then [heap budget](../../10-java-platform-at-scale/jvm-internals-and-gc#4-scenario-the-container-memory-budget) |
| Running but no traffic | Not ready, or label does not match | `kubectl get endpointslices` |
| Restarts regularly | Liveness probe too strict | `kubectl get events` |

## 10. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Kubernetes vs simpler platform (Cloud Run, ECS, App Service) | Portable, large ecosystem; operating effort | Quick, little operation; fewer options, more lock-in |
| One large cluster vs several | Better utilisation | Smaller blast radius; more to administer |
| CPU limit vs none | Predictable | Lower latency |
| Helm vs Kustomize | Parameters, packages; templates hard to read | Plain YAML with overlays; less flexible |
| Many small vs few large pods | Fine scaling, small loss | Less JVM overhead, better for caches |

## 11. Anti-patterns

- **No requests.** The scheduler is blind, and pods are evicted first.
- **A database check in the liveness probe.**
- **One replica in production.**
- **`kubectl apply` by hand** instead of through Git.
- **State in the pod:** sessions, files, caches without a source.
- **`@Scheduled` in a service with several replicas:** the job runs in each one. Use a CronJob or a [lock](../../07-distributed-systems/distributed-locks).
- **`cluster-admin` for pipelines and applications.**
- **Postponing upgrades.** Each minor version is supported for about 14 months.

## 12. Java / Platform Toolkit

| Need | Tool |
|---|---|
| Probes | Actuator, `/livez` and `/readyz` |
| Configuration | ConfigMap as files, `spring.config.import=configtree:` |
| Local cluster | kind, minikube |
| Local development against a cluster | Tilt, Skaffold, Telepresence |
| Check manifests | `kubeconform`, Kyverno, `kubectl diff` |
| Autoscaling by events | KEDA |
| Nodes on demand | Cluster Autoscaler, Karpenter |

## 13. Design Checklist

- [ ] Requests come from measurements, memory request equals limit
- [ ] Startup, readiness and liveness probes exist, without external dependencies in liveness
- [ ] At least 3 replicas, spread over zones
- [ ] A PodDisruptionBudget allows upgrades
- [ ] `terminationGracePeriodSeconds` fits the shutdown time
- [ ] The autoscaler uses a metric that reflects the bottleneck
- [ ] `maxReplicas` × pool size stays below the database limit
- [ ] Pods run as non-root, without extra rights and with a read-only file system
- [ ] Network policies deny by default
- [ ] All manifests are in Git and are checked
- [ ] Cluster upgrades are planned and practised

---

## 14. Interview Questions

1. **What happens when you apply a Deployment?**
   The API server stores it. Controllers create a ReplicaSet and pods, the scheduler assigns nodes, and kubelets start the containers.

2. **Request vs limit?**
   A request reserves and determines placement. A limit caps: memory excess kills, CPU excess throttles.

3. **Why can a pod with 40 % average CPU be throttled?**
   The quota applies per 100 ms. Many parallel threads use it up at the beginning of each period.

4. **Deployment or StatefulSet?**
   Deployment for interchangeable pods. StatefulSet when identity and own storage are needed.

5. **What does a PodDisruptionBudget do?**
   It limits simultaneous voluntary evictions, for example during upgrades. It does not help with crashes.

6. **Why does autoscaling not help with sudden peaks?**
   Measuring, node creation and JVM warm-up take minutes. You need reserve, scheduled scaling or a queue.

7. **Why is load on gRPC pods uneven?**
   A Service distributes connections. gRPC keeps one open, so balancing must happen per request.

8. **When would you advise against Kubernetes?**
   With few services, a small team and no special requirements. A managed container platform delivers sooner.

---

## 15. References

- Kubernetes documentation: *Concepts*, *Resource Management*, *Horizontal Pod Autoscaling*, *Disruptions* (kubernetes.io)
- Marko Lukša and Kevin Conner, *Kubernetes in Action* (2nd ed.)
- Brendan Burns et al., *Kubernetes: Up and Running* (3rd ed.)
- Bilgin Ibryam and Roland Huß, *Kubernetes Patterns* (2nd ed.)
- Gateway API documentation (gateway-api.sigs.k8s.io)
- KEDA documentation (keda.sh)

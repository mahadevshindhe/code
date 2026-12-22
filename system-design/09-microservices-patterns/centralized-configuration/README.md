# Centralized Configuration

> Status: DONE. Notes only, no runnable code.

## 1. Concept

**Configuration** is everything that differs between environments or may change without a code change: URLs, timeouts, pool sizes, limits, feature flags. **Centralized configuration** keeps it outside the application artifact, in one managed place, and delivers it to every service.

```mermaid
flowchart LR
    DEV["Engineer"] -->|"pull request"| GIT[("Git repo<br/>config files")]
    GIT --> CS["Config source<br/>Config Server / ConfigMap /<br/>Consul / cloud service"]
    V[("Vault / KMS<br/>secrets")] --> CS
    CS --> A["orders<br/>3 instances"]
    CS --> B["payments<br/>2 instances"]
    CS --> C["catalog<br/>5 instances"]
```

The goal is **build once, deploy everywhere**: the image tested in staging is exactly the one that runs in production, and only its configuration differs.

### Four kinds of settings

| Kind | Examples | Where it belongs |
|---|---|---|
| **Static app settings** | Bean wiring, framework defaults | In the artifact (`application.yml`) |
| **Environment config** | URLs, pool sizes, timeouts | Central config |
| **Secrets** | Passwords, API keys, certificates | [Secrets manager](../../11-security/secrets-management), never plain Git |
| **Feature flags** | "New checkout for 10 % of users" | Flag service, evaluated per request |

They differ in who changes them, how often, and how sensitive they are, so one tool rarely fits all four.

## 2. Why It Matters for an Architect

- **Configuration changes cause outages.** They often reach every instance within seconds and skip the tests and canary that code goes through. Treat them with the same care as code.
- **Consistency at scale.** With 40 services and 4 environments, hand-edited files drift apart.
- **Audit:** who changed the timeout, when and why? Git answers this for free.
- **It is a startup dependency.** If the config source is down, new instances may not start, possibly in the middle of an incident when you need to scale out.

## 3. Scenario: How Spring Cloud Config Works

```mermaid
sequenceDiagram
    participant O as orders (profile prod)
    participant CS as Config Server
    participant G as Git
    O->>CS: GET /orders/prod/main
    CS->>G: fetch branch main
    G-->>CS: files
    CS-->>O: merged property sources
    O->>O: create beans with these values
    Note over O,CS: Happens once at startup
```

The URL pattern is `/{application}/{profile}/{label}`, where the label is a Git branch, tag or commit.

| File in the config repo | Applies to |
|---|---|
| `application.yml` | Every service, every environment |
| `application-prod.yml` | Every service in prod |
| `orders.yml` | Orders, every environment |
| `orders-prod.yml` | Orders in prod: the most specific, so it wins |

Typical precedence for a Spring Boot client, highest first:

```mermaid
flowchart TB
    A["Command-line arguments"] --> B["System properties"]
    B --> C["Environment variables"]
    C --> D["Imported from Config Server"]
    D --> E["Packaged application-{profile}.yml<br/>and application.yml"]
    E --> F["Defaults in code"]
```

An unexpected value is usually explained by this list. The Actuator `env` endpoint shows which source supplied each property; secure it, because it can reveal sensitive values.

## 4. Scenario: Changing a Value at Runtime

| Approach | How | Good for |
|---|---|---|
| **Rolling restart** | Deploy new config like a new version | Most settings: safe, gradual, simple |
| **Refresh** | `POST /actuator/refresh` on one instance | Trying a change on one instance |
| **Refresh via bus** | Spring Cloud Bus sends the refresh to all instances over Kafka or RabbitMQ | Settings that must change quickly everywhere |
| **Watch / push** | Consul or a cloud SDK notifies the client | Log levels, limits |

```mermaid
sequenceDiagram
    participant G as Git
    participant CS as Config Server
    participant K as Bus (Kafka)
    participant A as orders-1
    participant B as orders-2
    G->>CS: webhook: config changed
    CS->>K: refresh event
    par every instance
        K-->>A: refresh
        A->>CS: fetch new values
    and
        K-->>B: refresh
        B->>CS: fetch new values
    end
    Note over A,B: For a short time instances run with different values
```

**What refresh changes in Spring:**

| Bean | After a refresh |
|---|---|
| `@RefreshScope` | Rebuilt on next use |
| `@ConfigurationProperties` with setters | Rebound in place |
| `@ConfigurationProperties` record (constructor binding) | Not rebound, because it is immutable. Add `@RefreshScope` to have it recreated |
| `@Value` in a normal singleton | Unchanged |
| Connection pools, server port | Normally unchanged: restart |

Prefer a **rolling restart** as the default. It gives gradual rollout, health checks and rollback at no extra cost. Keep live refresh for a short, deliberate list of settings.

## 5. Scenario: The Kubernetes Way

```mermaid
flowchart LR
    G[("Git")] -->|"Argo CD / Flux"| CM["ConfigMap"]
    SM[("Vault or<br/>cloud secrets")] -->|"External Secrets<br/>Operator"| S["Secret"]
    CM -->|"env or volume"| P["Pod"]
    S -->|"env or volume"| P
```

| Injected as | Updates when the ConfigMap changes? |
|---|---|
| Environment variable | No, needs a pod restart |
| Mounted volume | Yes, after a delay, but the app must reread the file |
| Mounted with `subPath` | No |

A common technique is to put a **hash of the config in the name or a pod annotation**. A config change then changes the Deployment, which triggers a normal rolling update with rollback. Kustomize's `configMapGenerator` does this automatically.

A Kubernetes `Secret` is only **base64-encoded**, which is not encryption. Enable encryption at rest and restrict access with RBAC.

### Which source?

| Option | Choose when |
|---|---|
| **ConfigMaps + GitOps** | Everything already runs on Kubernetes: the simplest default there |
| **Spring Cloud Config** | Mostly Spring services, on VMs or several platforms |
| **Consul / etcd** | You already run it and need watches |
| **AWS AppConfig / Azure App Configuration** | You want managed, gradual rollout and validation |
| **LaunchDarkly, Unleash, OpenFeature-compatible tools** | Feature flags with targeting |

## 6. Scenario: The Config Source Is Down

```mermaid
flowchart TB
    S["Instance starts"] --> Q{"Config source<br/>reachable?"}
    Q -->|yes| OK["Start with central config"]
    Q -->|no| R["Retry with backoff"]
    R -->|"recovers"| OK
    R -->|"still down"| D{"Policy"}
    D -->|"fail fast"| F["Exit. The orchestrator restarts it.<br/>Old instances keep serving"]
    D -->|"optional"| L["Start with packaged defaults:<br/>are they safe in production?"]
```

- **Running** instances are unaffected, as they already hold their configuration.
- **Fail fast** is the safer choice. An instance that starts with development defaults in production is worse than one that does not start.
- Run at least two Config Server instances, and check that they can serve from their local clone when Git is unreachable.

## 7. Scenario: Rolling Out a Config Change Safely

A typical incident: someone changes `timeout: 2000` to `timeout: 2`, thinking the unit is seconds. Every instance refreshes and every call fails.

```mermaid
flowchart LR
    PR["Pull request<br/>+ review"] --> V["Validate in CI<br/>types, ranges"]
    V --> ST["Staging"]
    ST --> CA["Canary:<br/>one instance"]
    CA -->|"healthy"| ALL["All instances"]
    CA -->|"errors"| RB["git revert"]
```

Each stage would have caught it: units in the value (`2s`), a minimum in validation, or a canary that failed alone.

## 8. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Central service vs files with the deployment | One view, shared defaults; runtime dependency | No extra dependency; repeated values |
| Live refresh vs restart | Fast; mixed state, skips the rollout process | Safe and uniform; slower |
| One config repo vs one per service | Easy global changes; wide access | Clear ownership; harder global changes |
| Shared defaults vs explicit per service | Less repetition; one edit affects everyone | Isolated; repetitive |
| Fail fast vs start with defaults | Never runs with wrong settings | Starts during an outage; may be misconfigured |
| Config Server vs ConfigMap | Works anywhere, Spring-aware | Native to Kubernetes, language-neutral |

## 9. Anti-patterns

- **Secrets in Git**, even private, even "temporarily". They remain in the history, so rotate them.
- **A different build per environment.** What you tested is not what you run.
- **`if (env.equals("prod"))` in code.** Use a named setting that describes the behaviour.
- **Everything configurable.** Each option adds a combination nobody tests.
- **Business data as config.** Price lists and tax tables belong in a database with proper management.
- **Numbers without units:** `timeout: 30`.
- **Unvalidated config** that fails at 3 a.m. on first use instead of at startup.
- **Manual `kubectl edit` in production:** it is lost or reverted on the next deployment.
- **Feature flags that never get removed.**

## 10. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Typed, validated settings | `@ConfigurationProperties` + `@Validated` |
| Config server and client | `spring-cloud-config-server`, `spring-cloud-starter-config` |
| Broadcast refresh | Spring Cloud Bus, `/actuator/busrefresh` |
| Mounted files | `spring.config.import=configtree:/etc/config/` |
| Secrets | Spring Cloud Vault, Spring Cloud AWS |
| Encrypted values in the repo | `{cipher}` values in Config Server, SOPS |

```yaml
# Client: stop if the config server is unavailable, after retrying.
# From Spring Cloud Config 5.1, retry is enabled here. Before 5.1, add spring-retry to the classpath instead.
spring:
  application:
    name: orders
  config:
    import: "configserver:http://config-server:8888"
  cloud:
    config:
      fail-fast: true
      retry:
        enabled: true
        max-attempts: 6      # includes the first call
```

```java
// Bad values stop the application at startup, not at the first request.
@Validated
@ConfigurationProperties("payment")
public record PaymentProperties(
        @NotNull URI baseUrl,
        @NotNull @DurationMin(millis = 100) @DurationMax(seconds = 10) Duration timeout,  // "2s"
        @Min(1) @Max(100) int maxConcurrentCalls) {}
```

A `Duration` property accepts `2s` or `500ms`. A plain number is read as milliseconds unless `@DurationUnit` says otherwise. With the lower limit above, the mistaken `timeout: 2` is rejected at startup.

## 11. Design Checklist

- [ ] The same artifact runs in every environment
- [ ] Settings are sorted into static, environment, secret and flag, each with a home
- [ ] No secrets in Git or in images
- [ ] Changes are reviewed, versioned and can be reverted
- [ ] Config is typed and validated at startup, with units in values
- [ ] Changes roll out gradually, not to every instance at once
- [ ] The list of live-refreshable settings is short and documented
- [ ] Behaviour is defined and tested for when the config source is down
- [ ] Config endpoints are secured (`env`, `refresh`, the Config Server itself)
- [ ] Each instance reports the config version it is running
- [ ] Each feature flag has an owner and a removal date

---

## 12. Interview Questions

1. **Why externalise configuration?**
   So that one tested artifact runs in every environment, and settings can change without a rebuild.

2. **Config vs secrets?**
   Both are external, but secrets need encryption, strict access control, audit and rotation, so they belong in a secrets manager.

3. **How does Spring Cloud Config choose values?**
   It merges files by application, profile and label. More specific files win, so `orders-prod.yml` beats `orders.yml`, which beats `application.yml`.

4. **What does `@RefreshScope` do?**
   It lets a bean be discarded on a refresh event and recreated with the new values on next use.

5. **How do you change a value without a restart?**
   Trigger a refresh, or use Spring Cloud Bus for all instances. A rolling restart is safer for most settings.

6. **What happens if the Config Server is down?**
   Running services continue. New instances retry and then either fail fast or start with defaults, depending on policy. Run several server instances.

7. **Do you need Spring Cloud Config on Kubernetes?**
   Often not. ConfigMaps with GitOps cover most needs. It remains useful for services outside the cluster, shared Spring-specific layering or a gradual migration.

8. **How do you prevent a bad config change from causing an outage?**
   Review, validation in CI and at startup, a canary rollout, monitoring and a quick revert.

---

## 13. References

- Adam Wiggins, *The Twelve-Factor App*, factor III, *Config* (12factor.net)
- Spring Cloud Config reference documentation (docs.spring.io)
- Spring Boot reference, *Externalized Configuration*
- Kubernetes documentation, *ConfigMaps* and *Secrets*
- Pete Hodgson, *Feature Toggles* (martinfowler.com, 2017)
- Chris Richardson, *Externalized configuration* (microservices.io)
- Google, *The Site Reliability Workbook*, chapters on configuration design

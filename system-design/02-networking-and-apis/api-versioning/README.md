# API Versioning

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

An API is a contract with clients you don't control and can't redeploy: mobile apps that users never update, partner integrations, other teams' services. **API versioning** is how you change that contract without breaking them.

The goal is **not** to have many versions. The goal is to:
1. Make most changes **backward compatible**, so no new version is needed.
2. When a break is unavoidable, run old and new side by side, migrate clients, and **retire** the old one on a published schedule.

### What counts as a breaking change

| Change | Response (server → client) | Request (client → server) |
|---|---|---|
| Add a field | ✅ Safe (if clients are tolerant readers) | ✅ Safe if optional, ❌ if required |
| Remove or rename a field | ❌ | ❌ |
| Change a field's type or format | ❌ | ❌ |
| Make a field optional or nullable | ❌ Clients assume it's there | ✅ |
| Make a field required | ✅ | ❌ |
| Add an enum value | ⚠️ Risky: clients with exhaustive switches break | ✅ |
| Remove an enum value | ✅ | ❌ |
| Change status codes, error format, pagination, auth, defaults, ordering, rate limits | ❌ (behavioral breaks count too) | ❌ |
| Add a new endpoint | ✅ | ✅ |

**Hyrum's Law:** with enough users, every observable behavior of your API, including field order, timing and error message text, will be depended on by somebody.

## 2. Why It Matters for an Architect

- **Breaking a client is an outage** for that client, often a paying partner or a mobile app version that will stay in the wild for years.
- **Every live version costs** code paths, tests, documentation, security patches and on-call knowledge. Versions must be retired, not just added.
- **Choosing the versioning scheme** affects routing (gateways and LBs route easily on the path), caching (`Vary`), documentation, SDK generation and client ergonomics.
- **Organizational scale:** across 100 services you need one versioning policy, automated breaking-change detection in CI and a deprecation process, or every team reinvents it.

## 3. Scenario: Where to Put the Version

[`CustomerApi`](src/main/java/com/sysdesign/versioning/api/CustomerApi.java) on a real server, with [`VersionResolver`](src/main/java/com/sysdesign/versioning/strategy/VersionResolver.java) accepting all four styles so you can compare them:

```
URI path                     GET /v1/customers/1
    -> 200 {"id":1,"name":"Ada Lovelace","email":"ada@example.com","city":"London","country":"GB"}
URI path                     GET /v2/customers/1
    -> 200 {"id":1,"firstName":"Ada","lastName":"Lovelace","email":"ada@example.com","city":"London","country":"GB"}
media type                   GET /customers/1 [Accept: application/vnd.shop.v3+json]
    -> 200 {"id":1,"firstName":"Ada","lastName":"Lovelace","email":"ada@example.com","address":{"city":"London","country":"GB"}}  (Content-Type application/vnd.shop.v3+json)
custom header                GET /customers/1 [API-Version: 2]
    -> 200 {"id":1,"firstName":"Ada","lastName":"Lovelace",...}
query param                  GET /customers/1?version=3
    -> 200 {"id":1,"firstName":"Ada",...,"address":{...}}
no version (pinned default)  GET /customers/1
    -> 200 {"id":1,"name":"Ada Lovelace",...}
```

| Strategy | Example | Pros | Cons | Used by |
|---|---|---|---|---|
| **URI path** | `/v2/customers/1` | Obvious, easy to route at gateways, easy to test in a browser, cache-friendly | The URL is supposed to identify the resource, not its representation; encourages versioning everything at once | Most public APIs (Google, Twitter/X, Twilio) |
| **Media type** (content negotiation) | `Accept: application/vnd.shop.v2+json` | RESTful; per-resource versions | Harder to test and discover; needs `Vary: Accept`; gateway routing is harder | GitHub (`application/vnd.github+json`) |
| **Custom header** | `API-Version: 2` or a date `2024-06-01` | Clean URLs; date-based versions work well | Invisible in URLs and logs unless you log it; needs `Vary` | Stripe (`Stripe-Version`), Azure (`api-version` query) |
| **Query parameter** | `?version=2` | Easy to use; optional | Mixes with filters; caching and routing quirks | Azure, AWS (`Version=`) |

**Pragmatic default:** URI path with a **major** version only (`/v1`), evolve compatibly inside it, and bump only for real breaks. Internal service-to-service APIs often skip URL versions and rely on compatible evolution plus consumer-driven contract tests.

**Never default to "latest".** A client that sends no version must get a **pinned** version (its first one, or the version pinned to its account as Stripe does). Otherwise shipping v3 silently breaks every client that never specified a version.

## 4. Scenario: Deprecation and Sunset

```
Deprecation: @1767225600
Sunset:      Wed, 30 Jun 2027 00:00:00 GMT
Link:        </v3/customers/1>; rel="successor-version"
Vary:        Accept, API-Version
v3 response has Deprecation? false
```

- `Deprecation` (RFC 9745): this version is deprecated since a date; it still works.
- `Sunset` (RFC 8594): after this date it stops working.
- `Link rel="successor-version"`: where to go.
- `Vary`: with header or media-type versioning, a shared cache must key on those headers or it serves v3 bodies to v1 clients.

A deprecation **process** matters more than the headers:
1. Announce in the changelog, docs, email and developer portal, with the timeline (e.g. 12 months for public APIs).
2. Send headers on every deprecated response.
3. **Measure usage per client** (API keys and gateway logs tell you who still calls v1) and contact them directly.
4. Brownouts: planned short windows where v1 returns errors, so forgotten clients surface before the final date.
5. Retire: `410 Gone` with a pointer to the new version.

## 5. Scenario: Unknown and Retired Versions

```
unknown path version         GET /v9/customers/1
    -> 404 {"status":404,"detail":"API version 9 does not exist; supported: [1, 2, 3]"}
unknown media type           GET /customers/1 [Accept: application/vnd.shop.v9+json]
    -> 406 {"status":406,"detail":"API version 9 does not exist; supported: [1, 2, 3]"}
garbage header               GET /customers/1 [API-Version: latest]
    -> 400 {"status":400,"detail":"API version must be a number, got 'latest'"}
retired beta                 GET /v0/customers/1
    -> 410 {"status":410,"detail":"API version 0 was retired; use one of [1, 2, 3]"}
```

Each failure gets the status that fits the strategy: 404 (no such resource path), 406 (can't produce that media type), 400 (bad header), 410 (existed, now gone). Always list the supported versions in the error.

## 6. Scenario: One Model, Version Adapters

Copying controllers per version (`CustomerControllerV1`, `V2`, `V3`) multiplies code and bugs. [`VersionAdapters`](src/main/java/com/sysdesign/versioning/api/VersionAdapters.java) keeps **one internal model** (the latest) and a chain of small downgrade steps:

```
  v3 nests address fields into an 'address' object
  v2 split 'name' into 'firstName' and 'lastName'
Adding v4 = one new adapter; v1-v3 clients are untouched and tested by the same chain.
```

A v1 request builds the v3 representation, then applies `3→2` and `2→1`. This is how Stripe supports many dated API versions with one codebase. Requests are handled the same way in reverse (upgrade old request shapes to the latest before the domain logic runs).

Limits: if versions differ in *behavior* (different business rules), adapters get complicated. Then separate handlers, or a new service, may be cleaner.

## 7. Scenario: Is This Change Breaking?

[`SchemaDiff`](src/main/java/com/sysdesign/versioning/compat/SchemaDiff.java) classifies changes, as oasdiff, openapi-diff and `buf breaking` do in CI:

```
response v1 -> v1.1 (add field, add enum value) -> overall RISKY
    RISKY: 'status' can now return [SUSPENDED]: exhaustive switches in clients break
    SAFE: added response field 'tier' (tolerant readers ignore it)
response v1 -> v2 (split name, id becomes string) -> overall BREAKING
    SAFE: added response field 'firstName' (tolerant readers ignore it)
    BREAKING: 'id' changed type integer -> string
    SAFE: added response field 'lastName' (tolerant readers ignore it)
    BREAKING: removed response field 'name'
request: email becomes required, optional field added -> overall BREAKING
    BREAKING: request field 'email' is now required
    SAFE: added optional request field 'marketingOptIn'
```

The same change can be safe in one direction and breaking in the other. Run this check on every pull request that touches the OpenAPI or proto contract.

## 8. Scenario: Tolerant Readers

[`ClientReaders`](src/main/java/com/sysdesign/versioning/tolerant/ClientReaders.java), after the server adds `loyaltyPoints` and a new tier `PLATINUM`:

```
strict client   -> crashes: unknown fields [loyaltyPoints]
tolerant client -> Customer[id=1, name=Ada, tier=STANDARD] (unknown tier mapped to a safe default)
```

Additive changes are only "non-breaking" if clients are built to tolerate them:
- Ignore unknown fields. Spring Boot's default Jackson config already does (`FAIL_ON_UNKNOWN_PROPERTIES=false`); don't turn it back on.
- Handle unknown enum values with a fallback (`@JsonEnumDefaultValue`, `READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE`), and use a `default` branch in switches.
- Read only the fields you need.

Publish these rules for your API consumers, and follow them in your own SDKs.

## 9. Evolving Without a New Version: Expand and Contract

To rename `name` to `firstName` + `lastName` without a breaking release:

```
1. Expand    : add firstName/lastName; keep name; write both, read either
2. Migrate   : clients move to the new fields (track usage of 'name')
3. Deprecate : mark 'name' deprecated in the spec and docs
4. Contract  : remove 'name' once usage is ~0 (or in the next major version)
```

The same pattern (parallel change) applies to database columns, events and protobuf fields. It is the main reason you rarely need a new major version.

## 10. Versioning Other Contracts

| Contract | Approach |
|---|---|
| gRPC / protobuf | Evolve by adding fields; package version (`shop.v1` → `shop.v2`) for breaks; `buf breaking` (see [gRPC](../grpc)) |
| GraphQL | No versions: add fields, `@deprecated`, remove after usage hits zero (see [GraphQL](../graphql)) |
| Events (Kafka) | Schema registry (Avro, Protobuf, JSON Schema) with BACKWARD/FORWARD/FULL compatibility modes; new topic for breaks |
| Webhooks | Version pinned per subscription; payload includes the version |
| SDKs | Semantic versioning; the major version tracks breaking API or SDK changes |

## 11. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Scheme | URI path: visible, simple routing | Header or media type: clean URLs, per-resource versions |
| Granularity | Global (`/v2` for everything) | Per resource or per endpoint |
| Version format | Integers (`v1`, `v2`): simple | Dates (`2024-06-01`): many small, well-documented changes |
| Implementation | Copy per version: isolation | One model + adapters: less code, needs discipline |
| Support window | Long: client-friendly | Short: less maintenance; partners may push back |
| Internal APIs | Formal versions | Compatible evolution + consumer-driven contract tests (Pact, Spring Cloud Contract) |

## 12. Anti-patterns

- **Versioning by default** (`/v1` → `/v2` for every release) instead of compatible evolution.
- **Breaking changes inside a version** ("it's just a rename").
- **Unpinned default version** that floats to latest.
- **No sunset dates and no usage tracking:** v1 lives forever.
- **Copy-paste controllers per version** that drift apart, so bug fixes land in one but not another.
- **Strict clients** (fail on unknown fields), so every additive change becomes a breaking one.
- **Forgetting behavior:** same schema, different validation rules, defaults or sort order is still a break.
- **Missing `Vary`** with header-based versioning behind a CDN.

## 13. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Built-in versioning | **Spring Framework 7 / Boot 4 API versioning**: `@GetMapping(version = "1.1")`, `ApiVersionConfigurer` (path, header, query or media-type resolution), supported versions and deprecation handling |
| Before Spring 7 | Path prefixes per controller, `@RequestMapping(headers = "API-Version=2")`, or `produces = "application/vnd.shop.v2+json"` |
| Client side | `RestClient` / `@HttpExchange` with `ApiVersionInserter` (Spring 7) |
| Tolerant JSON | Jackson defaults in Boot (`FAIL_ON_UNKNOWN_PROPERTIES=false`), `@JsonEnumDefaultValue`, `@JsonIgnoreProperties(ignoreUnknown = true)` |
| Breaking change detection | oasdiff / openapi-diff (OpenAPI), `buf breaking` (protobuf), Confluent Schema Registry (events) |
| Contract tests | Pact, Spring Cloud Contract |
| Gateway routing | Spring Cloud Gateway / Kong / Apigee route `/v1/**` and `/v2/**` to different backends if needed |
| Usage tracking | Gateway access logs and metrics tagged with API version + client id |

## 14. Design Checklist

- [ ] Written versioning policy: scheme, what counts as breaking, support window, deprecation process
- [ ] Default version pinned, never "latest"
- [ ] Breaking change detection in CI on every contract change
- [ ] Clients and SDKs are tolerant readers (unknown fields and enum values)
- [ ] Expand/contract used for renames and restructuring
- [ ] Deprecation + Sunset + successor Link headers; usage per version per client monitored
- [ ] `Vary` set when the version is in a header or media type
- [ ] Old versions implemented as adapters over one model where possible
- [ ] Retired versions return 410 with guidance

## 15. Code Examples

| Package | Scenario |
|---|---|
| [`strategy`](src/main/java/com/sysdesign/versioning/strategy) | Resolve version from path, media type, header or query; pinned default; 404/406/400/410 |
| [`api`](src/main/java/com/sysdesign/versioning/api) | Real server with three versions, deprecation and sunset headers, `Vary`, and the adapter chain |
| [`compat`](src/main/java/com/sysdesign/versioning/compat) | Breaking/risky/safe classification for request and response schemas |
| [`tolerant`](src/main/java/com/sysdesign/versioning/tolerant) | Strict vs tolerant client readers |

### Run it

From `02-networking-and-apis/`:

```bash
mvn test -pl api-versioning
java -cp api-versioning/target/classes com.sysdesign.versioning.VersioningDemo
```

---

## 16. Interview Questions

1. **How do you version a REST API?**
   Prefer compatible evolution. For real breaks, use a major version (usually in the path), run versions side by side, deprecate with headers and a timeline, track usage, and retire.

2. **URI vs header vs media-type versioning?**
   URI: visible, easy routing and caching, but less "pure". Header or media type: clean URLs and per-resource versions, but less discoverable and needs `Vary`. Many teams pick URI for public APIs.

3. **Which changes are breaking?**
   Removing, renaming or retyping fields; making response fields optional; making request fields required; removing accepted values; changing behavior, errors or auth. Adding optional fields and endpoints is safe, assuming tolerant readers.

4. **How do you rename a field without breaking clients?**
   Expand and contract: add the new field, populate both, migrate clients while tracking usage, deprecate, then remove.

5. **How do you avoid maintaining many versions in code?**
   One internal model, with adapters that translate between versions at the edge (the Stripe approach), plus short support windows and active retirement.

6. **What should the API return when no version is given?**
   A pinned version (oldest supported, or the version pinned to the client account), never the latest, so new releases don't silently change behavior.

7. **How do you retire an old version?**
   Announce, add Deprecation/Sunset headers, measure usage per client, contact heavy users, run brownouts, then return 410 Gone with migration guidance.

8. **How do you prevent accidental breaking changes across 50 teams?**
   Contract-first specs in the repo, automated diff checks (oasdiff, `buf breaking`, schema registry compatibility) as CI gates, and consumer-driven contract tests.

9. **What is a tolerant reader and why does it matter?**
   A client that ignores unknown fields and handles unknown enum values. Without tolerant readers, every additive server change becomes a breaking change.

10. **How is versioning different for events than for REST?**
    Events are stored and replayed, so a consumer may read years-old messages. Use a schema registry with compatibility modes, keep changes additive, and create a new topic or event type for breaks.

---

## 17. References

- RFC 8594 (Sunset header), RFC 9745 (Deprecation header)
- Stripe engineering blog, *APIs as infrastructure: future-proofing Stripe with versioning*
- Microsoft *REST API Guidelines*, Versioning; Google AIP-180 (Backwards compatibility) and AIP-185 (API versioning)
- Martin Fowler, *Tolerant Reader*, *ParallelChange* (expand/contract)
- Spring Framework 7 reference, *API Versioning*
- Hyrum's Law: https://www.hyrumslaw.com

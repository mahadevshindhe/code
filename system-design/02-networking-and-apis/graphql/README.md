# GraphQL

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

**GraphQL** (Facebook 2012, open-sourced 2015) is a query language and runtime for APIs. The server publishes a **typed schema**; the client sends a **query** describing exactly the fields and relations it wants, and gets back JSON of exactly that shape, in one round trip, from one endpoint (`POST /graphql`).

```graphql
# Schema (SDL), published by the server
type Query   { user(id: ID!): User   users(limit: Int = 10): [User!]! }
type User    { id: ID!  name: String!  email: String!  bio: String  posts: [Post!]! }
type Post    { id: ID!  title: String!  body: String!  author: User!  comments: [Comment!]! }
type Comment { id: ID!  text: String!  author: User! }
type Mutation { addComment(postId: ID!, text: String!): Comment! }
type Subscription { commentAdded(postId: ID!): Comment! }
```

```graphql
# Query, written by the client
query UserPage { user(id: 1) { name posts { title } } }
```
```json
{"data":{"user":{"name":"user1","posts":[{"title":"Post 1"},{"title":"Post 2"},{"title":"Post 3"}]}}}
```

### Operations

| Operation | Purpose | Transport |
|---|---|---|
| `query` | Read (fields may resolve in parallel) | HTTP POST (or GET for cacheable persisted queries) |
| `mutation` | Write (top-level fields run in order) | HTTP POST |
| `subscription` | Push events to the client | WebSocket (`graphql-ws`) or SSE |

### How execution works

The server parses the query, **validates** it against the schema, then walks it calling a **resolver** per field. `Query.user` loads a user, `User.posts` loads that user's posts, and so on. Each resolver can hit a different source (database, REST service, gRPC, cache). That flexibility is why GraphQL is popular as an aggregation layer, and the per-field resolvers are where its performance problems come from.

## 2. Why It Matters for an Architect

- **Client-driven data fetching.** Mobile and web teams build screens without waiting for backend teams to add endpoints. The **BFF (Backend for Frontend)** pattern often becomes a GraphQL layer.
- **Aggregation over microservices.** One graph over many services: schema stitching, or **federation** (Apollo Federation, Netflix DGS, Spring for GraphQL with federation), where each team owns a subgraph.
- **New failure modes.** N+1 queries, unbounded query cost (DoS), harder HTTP caching, errors returned with HTTP 200, and field-level authorization.
- **Contract evolution:** no URL versioning. You evolve the schema continuously (add fields, deprecate old ones), which needs schema governance and usage tracking.

## 3. Scenario: Exactly the Fields You Need

[`GraphQlDemo`](src/main/java/com/sysdesign/graphql/GraphQlDemo.java) against the in-memory [`BlogStore`](src/main/java/com/sysdesign/graphql/data/BlogStore.java):

```
query:    { user(id: 1) { name posts { title } } }
response: {"data":{"user":{"name":"user1","posts":[{"title":"Post 1"},{"title":"Post 2"},{"title":"Post 3"}]}}}
REST: GET /users/1 (195 bytes) + GET /users/1/posts (1816 bytes) = 2 round trips, 2011 bytes
GraphQL: 1 round trip, 101 bytes
```

- **Over-fetching:** REST returned bios and post bodies the screen never shows (20× the bytes).
- **Under-fetching:** REST needed two sequential round trips. On a 300 ms mobile RTT that alone is 0.6 s.
- A REST BFF endpoint per screen gets the same result, but every screen change needs a backend deploy.

## 4. Scenario: The N+1 Problem and DataLoader

[`Executor`](src/main/java/com/sysdesign/graphql/exec/Executor.java) runs the same query with naive resolvers and with batching:

```
query Feed { users(limit: 10) { name posts { title comments { text author { name } } } } }

naive resolvers: 101 database queries
  SELECT * FROM users LIMIT 10
  SELECT * FROM posts WHERE author_id IN (1)
  SELECT * FROM posts WHERE author_id IN (2)
  SELECT * FROM posts WHERE author_id IN (3)
  ... 97 more

batched (DataLoader): 4 database queries
  SELECT * FROM users LIMIT 10
  SELECT * FROM posts WHERE author_id IN (1,2,3,4,5,6,7,8,9,10)
  SELECT * FROM comments WHERE post_id IN (1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,1...)
  SELECT * FROM users WHERE id IN (2,3,4,5,6,7,8,9,10,1)
```

Naive: 1 + 10 users' posts + 30 posts' comments + 60 comments' authors = **101 queries**. This is the classic N+1, and it gets worse with every nesting level.

**DataLoader** collects every key requested at one level of execution, then calls a **batch function** once (`WHERE id IN (...)`). It also deduplicates and caches per request: the same author appears once in the `IN` list. The result is one query per level, whatever the data size.

In Spring for GraphQL, use `@BatchMapping`, which is DataLoader with no boilerplate:

```java
@Controller
class PostController {
    @QueryMapping
    List<User> users(@Argument int limit) { return userRepo.findAll(Limit.of(limit)); }

    @BatchMapping                       // one call for all users at this level
    Map<User, List<Post>> posts(List<User> users) {
        return postRepo.findByAuthorIdIn(ids(users)).stream().collect(groupingBy(p -> byId(users, p.authorId())));
    }
}
```

## 5. Scenario: Validation Before Execution

```
{ user(id: 1) { name password } }    -> {"errors":[{"message":"Cannot query field 'password' on type 'User'"}]}
{ user { name } }                    -> {"errors":[{"message":"Field 'user' requires argument 'id'"}]}
{ users { posts } }                  -> {"errors":[{"message":"Field 'posts' of type 'Post' must have a selection of subfields"}]}
{ users { name }                     -> {"errors":[{"message":"Syntax error: expected a name at 16"}]}
```

The schema is a strongly typed contract. Invalid queries fail before any resolver runs, and tooling (GraphiQL, codegen, IDE plugins) gets autocomplete and type-safe clients from it.

### Errors and partial results

GraphQL usually answers **HTTP 200** even on errors, with `{"data": {...partial...}, "errors": [...]}`. If one resolver fails, the rest of the response still comes back. Consequences:
- Monitoring must parse the `errors` array; HTTP status dashboards show everything green.
- Clients must handle partial data. Mark fields non-null (`!`) carefully: a null in a non-null field nulls its parent.
- For expected domain errors (validation, "out of stock"), many teams model **errors as data** with union types (`union PlaceOrderResult = Order | OutOfStock`).

## 6. Scenario: Depth and Cost Limits

[`QueryAnalyzer`](src/main/java/com/sysdesign/graphql/limits/QueryAnalyzer.java) runs before execution:

```
depth 5, cost   4220 -> allowed
depth 8, cost 312110 -> Query depth 8 exceeds the maximum of 6
depth 4, cost 222000 -> Query cost 222000 exceeds the maximum of 5000
```

A public GraphQL endpoint lets anyone write a query whose cost grows exponentially (`author { posts { comments { author { posts ...`). Defenses, in order of strength:

| Defense | How |
|---|---|
| Depth limit | Reject nesting beyond N (`MaxQueryDepthInstrumentation`) |
| Cost / complexity analysis | Each field costs 1, lists multiply by their page size; reject above a budget (`MaxQueryComplexityInstrumentation`) |
| Pagination required | No unbounded lists: `posts(first: 20)` with a max |
| Timeouts | Per request and per resolver |
| Rate limit by cost | Budget of "points" per client per minute (GitHub, Shopify do this) |
| **Persisted queries / allowlist** | Clients register queries at build time and send only a hash. Arbitrary queries are rejected in production. The strongest option for first-party apps |
| Disable introspection in production | Defense in depth, not a real control |

## 7. Caching

- **HTTP caching is harder**: everything is POST to one URL. Options: **persisted queries over GET** (`/graphql?id=<sha256>`) so CDNs can cache, and response cache hints (`@cacheControl(maxAge: 60)`).
- **Client caches** (Apollo Client, Relay, urql) normalize objects by `__typename` + `id`, so give every type an `id`.
- **Server side:** DataLoader caches per request. Use Redis or Caffeine behind resolvers for cross-request caching.

## 8. Federation: One Graph, Many Teams

```
                 ┌────────────── Router / Gateway ──────────────┐
client ─query──► │ plans the query across subgraphs, merges results │
                 └───────┬──────────────┬───────────────┬────────┘
                    Users subgraph   Orders subgraph   Reviews subgraph
                    (team A, Java)   (team B, Java)    (team C, Node)
```

- Each team owns a **subgraph** and can extend other teams' types (`type User @key(fields: "id") { orders: [Order] }`).
- The router (Apollo Router, Cosmo, Hive) builds a query plan. Each subgraph must resolve entities by key in batches, which is the N+1 problem again at the service level.
- Governance: schema registry, composition checks in CI, breaking change detection against real client usage.
- Federation adds a hop and a critical component (the router). Use it when many teams contribute to one graph, not for 3 services.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| API style for UIs | GraphQL: flexible, one round trip, typed | REST/BFF: simple, cacheable, mature tooling and security |
| Internal service calls | GraphQL: rarely worth it | gRPC/REST: simpler, faster, explicit |
| Query freedom | Arbitrary queries: great DX and exploration | Persisted queries: safe, cacheable, no ad-hoc queries |
| Errors | `errors` array + partial data | Errors as typed union results: explicit, more schema |
| Schema ownership | Monolithic schema: simple | Federation: team autonomy, more infrastructure |
| Real-time | Subscriptions: integrated | Separate SSE/WebSocket channel: simpler to scale |

## 10. Anti-patterns

- **Resolvers without batching:** N+1 against the database or downstream services.
- **No depth, cost or pagination limits** on a public endpoint.
- **Exposing the database schema 1:1** as the GraphQL schema. Design for client use cases.
- **Authorization only at the endpoint.** Every field and object needs checks (`user.email` may be private); put them in the domain or service layer, not in each resolver by hand.
- **Monitoring only HTTP status codes**, which miss every GraphQL error.
- **Versioning the graph** (`/graphql/v2`) instead of evolving it with `@deprecated`.
- **Using GraphQL as a magic fix** for a slow backend: it only moves the aggregation.

## 11. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Engine | graphql-java |
| Spring | **Spring for GraphQL**: `@QueryMapping`, `@MutationMapping`, `@SchemaMapping`, `@BatchMapping`, `@SubscriptionMapping` |
| Alternative framework | Netflix DGS (now built on Spring for GraphQL) |
| Batching | `DataLoader` (java-dataloader), `@BatchMapping`, `BatchLoaderRegistry` |
| Limits | `MaxQueryDepthInstrumentation`, `MaxQueryComplexityInstrumentation`, persisted queries |
| Pagination | Cursor connections (Relay spec), `ScrollSubrange` with Spring Data |
| Federation | Apollo Federation JVM (`federation-graphql-java-support`), DGS federation |
| Testing | `GraphQlTester`, `HttpGraphQlTester`, `@GraphQlTest` |
| Client | `HttpGraphQlClient`, Apollo Kotlin (Android) |
| Observability | Micrometer observation in Spring for GraphQL (per-field timings), Apollo Studio, GraphQL Hive |

## 12. Design Checklist

- [ ] Schema designed around client use cases, reviewed like an API contract
- [ ] Every relation resolver batched (`@BatchMapping` / DataLoader)
- [ ] Depth limit, cost limit, max page sizes, and timeouts configured
- [ ] Persisted queries for first-party clients; introspection off in production
- [ ] Field-level authorization in the domain layer
- [ ] Error strategy chosen (`errors` array vs union result types); monitoring parses errors
- [ ] Deprecation process: `@deprecated(reason:)`, field usage tracking, removal after clients migrate
- [ ] Caching plan (persisted GET + CDN, client normalized cache, server-side caches)
- [ ] Federation only if multiple teams share one graph

## 13. Code Examples

| Package | Scenario |
|---|---|
| [`parser`](src/main/java/com/sysdesign/graphql/parser) | Recursive-descent parser for selection sets and arguments |
| [`exec`](src/main/java/com/sysdesign/graphql/exec) | Schema, level-by-level executor with naive vs batched (DataLoader-style) resolvers |
| [`limits`](src/main/java/com/sysdesign/graphql/limits) | Validation, depth and cost analysis |
| [`data`](src/main/java/com/sysdesign/graphql/data) | In-memory users/posts/comments store that logs every "SQL" query |

The parser and executor implement the core GraphQL ideas in plain Java. In a real project, use Spring for GraphQL (graphql-java underneath).

### Run it

From `02-networking-and-apis/`:

```bash
mvn test -pl graphql
java -cp graphql/target/classes com.sysdesign.graphql.GraphQlDemo
```

---

## 14. Interview Questions

1. **What problems does GraphQL solve compared to REST?**
   Over-fetching, under-fetching (multiple round trips) and endpoint proliferation for different clients, plus a typed, introspectable contract.

2. **What is the N+1 problem in GraphQL and how do you fix it?**
   Per-field resolvers make one query per parent object. DataLoader batches all keys at a level into one call (and dedupes and caches per request), turning N+1 into one query per level.

3. **How do you protect a GraphQL API from expensive queries?**
   Depth and cost limits, mandatory pagination, timeouts, cost-based rate limiting, and persisted queries (allowlist) for first-party clients.

4. **How does caching work with GraphQL?**
   HTTP caching is limited (POST to one URL). Use persisted queries over GET for CDN caching, normalized client caches by `id`, DataLoader per request, and application caches behind resolvers.

5. **How are errors returned?**
   Usually HTTP 200 with an `errors` array and possibly partial `data`. Domain errors are often better modeled as union result types.

6. **How do you version a GraphQL API?**
   You usually don't. You evolve it: add fields, `@deprecated` old ones, track field usage and remove them once unused. Breaking changes are caught in CI against a schema registry.

7. **What is federation and when would you use it?**
   Multiple team-owned subgraphs composed into one supergraph by a router that plans queries across them. Use it when many teams contribute to one client-facing graph.

8. **Where do you put authorization in GraphQL?**
   In the business or domain layer that resolvers call, per object and field, not only at the HTTP endpoint, because any query can reach any field.

9. **GraphQL vs a REST BFF?**
   Both tailor data to a client. GraphQL lets clients change their data needs without backend deploys and gives typed tooling, but costs more runtime complexity, caching and security work.

10. **How do subscriptions scale?**
    They are long-lived WebSocket or SSE connections. You need sticky or stateful connection servers, a pub/sub backplane (Redis, Kafka) to fan events out across nodes, and limits per connection (see [WebSockets and SSE](../websockets-and-sse)).

---

## 15. References

- GraphQL specification and *Learn* section: https://graphql.org
- Spring for GraphQL reference: https://docs.spring.io/spring-graphql/reference/
- graphql-java docs, *Batching (DataLoader)* and *Instrumentation*
- Apollo docs, *Federation* and *Persisted queries*
- Marc-André Giroux, *Production Ready GraphQL*
- OWASP *GraphQL Cheat Sheet*
- Netflix Tech Blog, *How Netflix Scales its API with GraphQL Federation*

# WebSockets and SSE

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

Plain HTTP is request/response: the server can only speak when asked. Real-time features (chat, notifications, live prices, dashboards, collaborative editing, order tracking) need the server to **push**. The options:

| Technique | How | Direction |
|---|---|---|
| **Short polling** | Client asks every N seconds | Client → server |
| **Long polling** | Server holds the request until there is news or a timeout; the client immediately asks again | Server → client (emulated) |
| **SSE** (Server-Sent Events) | One long-lived HTTP response with `Content-Type: text/event-stream`; the server writes events as they happen | Server → client |
| **WebSocket** | HTTP `Upgrade` to a full-duplex framed protocol over the same TCP connection | Both ways |
| WebTransport / HTTP/3 | Streams and datagrams over QUIC | Both ways (emerging) |
| Webhooks | Server calls *another server's* URL | Server → server |

### SSE on the wire

```
GET /events HTTP/1.1
Accept: text/event-stream
Last-Event-ID: 41                <- sent automatically by the browser on reconnect

HTTP/1.1 200 OK
Content-Type: text/event-stream
Cache-Control: no-cache

retry: 1000                      <- reconnect delay in ms
                                 
id: 42
event: order-status
data: {"orderId":7,"status":"SHIPPED"}
                                 <- blank line = dispatch the event
: heartbeat                      <- comment line keeps proxies from timing out
```

Browser API: `new EventSource("/events")`. It reconnects automatically and resumes with `Last-Event-ID`.

### WebSocket on the wire

```
GET /chat HTTP/1.1
Upgrade: websocket
Connection: Upgrade
Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==
Sec-WebSocket-Version: 13

HTTP/1.1 101 Switching Protocols
Upgrade: websocket
Connection: Upgrade
Sec-WebSocket-Accept: s3pPLMBiTxaQ9kYGzzhZRbK+xOo=
```

After `101`, both sides exchange **frames**: text, binary, ping/pong, close. Client-to-server frames are XOR-**masked** with a random key, which stops cache-poisoning attacks on intermediaries.

### SSE vs WebSocket

| | SSE | WebSocket |
|---|---|---|
| Direction | Server → client (client sends with normal HTTP requests) | Full duplex |
| Protocol | Plain HTTP: works through proxies, gateways, HTTP/2 multiplexing | Upgrade; some proxies and firewalls interfere |
| Reconnect and resume | Built in (`retry`, `Last-Event-ID`) | You build it |
| Data | UTF-8 text | Text and binary |
| Auth | Cookies or headers on the HTTP request (EventSource can't set headers; use cookies or a token in the URL) | Handshake request only; send a token in the first message or a cookie |
| Browser connection limit | 6 per host on HTTP/1.1 (no limit issue on HTTP/2) | Not limited the same way |
| Best for | Notifications, feeds, dashboards, LLM token streaming, progress | Chat, games, collaborative editing, trading UIs |

**Default to SSE** when the client mostly listens. Choose WebSocket when the client also sends frequent, low-latency messages.

## 2. Why It Matters for an Architect

- **Connections become state.** A REST server forgets you after each response. A push server holds 100,000 open sockets, each pinned to a specific node. That changes load balancing, deployments, autoscaling and capacity planning.
- **Fan-out across nodes** needs a backplane (Redis pub/sub, Kafka, NATS), because the sender and receiver are usually connected to different servers.
- **Delivery guarantees are your problem.** Connections drop all the time (mobile networks, deploys, LB idle timeouts). You need ids, resume, replay buffers and resync.
- **Backpressure:** a slow client must not make the server buffer without bound.
- **Infrastructure limits:** LB idle timeouts (AWS ALB defaults to 60 s), proxy buffering, file descriptor limits, ephemeral ports, memory per connection.

## 3. Scenario: Polling vs Push

[`PushVsPoll`](src/main/java/com/sysdesign/realtime/polling/PushVsPoll.java), with 100,000 clients each getting one event per minute:

```
short polling every 5 s       20000 req/s  avg delay   2.5 s  empty responses  92%  open connections 0
short polling every 30 s       3333 req/s  avg delay  15.0 s  empty responses  50%  open connections 0
long polling (30 s hold)       5000 req/s  avg delay   0.0 s  empty responses  67%  open connections 100,000
SSE / WebSocket push              0 req/s  avg delay   0.0 s  empty responses   0%  open connections 100,000
```

Short polling trades latency against load and wastes most requests. Push removes the requests but holds connections. That is a cheap trade on virtual threads or event loops, and an expensive one on thread-per-connection servers. Polling is still a fine choice when updates are rare and a few seconds of delay is acceptable. It is simpler and stateless.

## 4. Scenario: SSE with Resume

[`SseServer`](src/main/java/com/sysdesign/realtime/sse/SseServer.java) is a real HTTP server on virtual threads. [`SseClient`](src/main/java/com/sysdesign/realtime/sse/SseClient.java) parses the stream like `EventSource`:

```
live:            [Event[id=1, ..., data=order 1 placed], Event[id=2, ..., data=order 1 paid], Event[id=3, ..., data=order 1 packed]]
connection dropped; 2 events published while the client was away
after reconnect: [Event[id=4, ..., data=order 1 shipped], Event[id=5, ..., data=order 2 placed], Event[id=6, ..., data=order 2 paid]]
```

The server keeps a **replay buffer** of recent events. On reconnect, the client sends `Last-Event-ID: 3`, and the server **replays and subscribes atomically** (under one lock), so no event falls into the gap. In a cluster the buffer must be shared: Redis Streams, Kafka, or a database table of events.

## 5. Scenario: Too Far Behind: Resync

With a replay buffer of 5 events, the client disconnects after event 2 while 10 more are published:

```
  Event[id=7, type=resync, data=missed events 3..7 are gone; reload state]
  Event[id=8, type=message, data=price 107]
  ...
  Event[id=12, type=message, data=price 111]
```

Buffers are finite. When the gap can't be filled, **say so explicitly** so the client reloads current state through the normal API and then continues from the stream. Silently skipping events is how dashboards end up wrong.

General pattern: **push is a hint and the API is the truth.** Design the stream so a client can always recover by re-fetching state.

## 6. Scenario: The WebSocket Protocol

[`WebSocketProtocol`](src/main/java/com/sysdesign/realtime/websocket/WebSocketProtocol.java) implements the handshake key and frame codec, checked against the RFC 6455 examples:

```
GET /chat HTTP/1.1 | Upgrade: websocket | Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==
HTTP/1.1 101 Switching Protocols | Sec-WebSocket-Accept: s3pPLMBiTxaQ9kYGzzhZRbK+xOo=
server -> client "Hello" (unmasked): 81 05 48 65 6c 6c 6f
client -> server "Hello" (masked):   81 85 37 fa 21 3d 7f 9f 4d 51 58 -> decodes to "Hello"
ping frame: 89 00 | 300-byte text frame header: 81 7e 01 2c
```

- `81` = FIN + opcode 1 (text). `05` = length 5. Lengths of 126+ use 2 extra bytes (`7e 01 2c` = 300) and 65,536+ use 8.
- **Ping/pong** detects dead connections. TCP alone can take hours to notice a vanished mobile client. Send pings every 20–30 s, which also keeps NATs and LBs from closing idle connections.
- WebSocket gives you frames, not semantics. You still need a message protocol on top: STOMP (Spring), JSON with a `type` field, or `graphql-ws`.

## 7. Scenario: Scaling Out Needs a Backplane

[`ChatCluster`](src/main/java/com/sysdesign/realtime/fanout/ChatCluster.java), with alice, bob and carol on three different nodes:

```
no backplane:        bob got [], carol got []
with Redis backplane: bob got [alice: standup in 5 min], carol got [alice: standup in 5 min]
```

```
            ┌────────── Redis pub/sub / Kafka / NATS ───────────┐
            ▲ publish          │ deliver             │ deliver
         node 0             node 1               node 2
         (alice)            (bob)                (carol)
```

- Each node subscribes to the channels (rooms, users) its connected clients care about, and delivers locally.
- Redis pub/sub is fire-and-forget: if a node is down, messages are lost. Use Redis Streams or Kafka when you need replay.
- For **user-targeted** messages at large scale, keep a connection registry (user → node) instead of broadcasting to every node.
- Managed alternatives: AWS API Gateway WebSockets, Azure Web PubSub, Pusher, Ably.

## 8. Scenario: Slow Consumers

```
desktop received 200, phone disconnected: true, slow consumers cut: 1
Server memory stays bounded; the phone reconnects and resyncs (scenario 3).
```

A client on a bad network reads slower than you publish. If the server buffers for it without limit, one slow phone can exhaust heap for everyone. Give each connection a **bounded outbox**. When it fills, either drop old messages (fine for prices: only the latest matters, called conflation) or disconnect the client and let it resync. Spring's `ConcurrentWebSocketSessionDecorator(session, sendTimeLimit, bufferSizeLimit)` does exactly this.

## 9. Operating Persistent Connections

| Concern | What to do |
|---|---|
| Load balancing | L7 LB with WebSocket support; least-connections, not round robin (connections are long and uneven) |
| Idle timeouts | Heartbeats more often than the LB idle timeout (ALB default 60 s) |
| Deployments | Draining: stop accepting, tell clients to reconnect (close code 1012 "service restart" or an SSE event), stagger reconnects with jitter to avoid a thundering herd |
| Autoscaling | Scale on connection count and memory, not CPU; existing connections don't move to new nodes |
| Capacity | Memory per connection (buffers + session state). File descriptor limits (`ulimit -n`). Virtual threads or reactive I/O for 100k+ connections per node |
| Auth | Authenticate at the handshake; re-validate on token expiry; authorize every subscription (topic/room) |
| Security | Check `Origin` on the WebSocket handshake (cross-site WebSocket hijacking), use `wss://`, rate limit incoming messages, cap message size |
| Proxies | Disable response buffering for SSE (`X-Accel-Buffering: no` for NGINX) |

## 10. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Mechanism | SSE: simple, HTTP-native, auto-resume | WebSocket: bidirectional, binary, lower per-message overhead |
| Updates rare, latency tolerant | Polling: stateless, cache-friendly | Push: instant, connection management |
| Backplane | Redis pub/sub: simple, fast, lossy | Kafka / Redis Streams: replayable, more operations |
| Connection tier | Inside each service | Dedicated gateway (e.g. a "realtime" service or managed service) that owns sockets; business services publish events |
| Slow client policy | Drop or conflate messages | Disconnect and resync |

## 11. Anti-patterns

- **Push without a recovery path**: no ids, no replay, no resync, so missed events are lost silently.
- **Unbounded per-connection buffers.**
- **No heartbeats**, so the LB silently cuts connections and the server holds zombies.
- **Broadcasting every message to every node** at scale, instead of routing by subscription.
- **Business logic inside socket handlers** that makes connection servers stateful in ways that block scaling. Keep the socket tier thin.
- **Round-robin LB for long-lived connections**, which leaves new nodes empty after scale-out.
- **Treating WebSocket as a replacement for REST.** Request/response semantics, caching, status codes and tooling are lost. Use it only for the real-time part.

## 12. Java / Spring Toolkit

| Need | Tool |
|---|---|
| SSE (MVC) | `SseEmitter` (set a timeout; complete it on disconnect) |
| SSE (WebFlux) | `Flux<ServerSentEvent<T>>` with `id`, `event`, `retry` |
| WebSocket (raw) | Spring `WebSocketHandler`, Jakarta WebSocket (`@ServerEndpoint`) |
| WebSocket + messaging | Spring STOMP: `@MessageMapping`, `SimpMessagingTemplate`, `convertAndSendToUser` |
| Cluster fan-out | STOMP **broker relay** to RabbitMQ/ActiveMQ, or Redis pub/sub (`RedisMessageListenerContainer`) |
| Backpressure | `ConcurrentWebSocketSessionDecorator(sendTimeLimit, bufferSizeLimit)`, Reactor `onBackpressureLatest()` |
| JDK client | `java.net.http.WebSocket` (HttpClient), `HttpResponse.BodyHandlers.ofLines()` for SSE |
| GraphQL subscriptions | Spring for GraphQL over WebSocket (`graphql-ws`) or SSE |
| Scale | Virtual threads (Java 21+) or Netty/WebFlux for 100k+ connections |

## 13. Design Checklist

- [ ] SSE vs WebSocket vs polling chosen from the traffic pattern
- [ ] Events have ids; reconnect resumes; replay buffer is sized and shared across nodes; resync path exists
- [ ] Backplane chosen (lossy vs replayable) and routing by subscription
- [ ] Heartbeats shorter than every idle timeout on the path
- [ ] Bounded outbox per connection, with a slow-consumer policy
- [ ] Graceful drain on deploy, reconnect with jitter
- [ ] Authentication at connect, authorization per subscription, `Origin` check, message size and rate limits
- [ ] Capacity planned for connections (memory, file descriptors), scaled on connection count

## 14. Code Examples

| Package | Scenario |
|---|---|
| [`polling`](src/main/java/com/sysdesign/realtime/polling) | Request rate, delay and waste of short polling, long polling and push |
| [`sse`](src/main/java/com/sysdesign/realtime/sse) | Real SSE server and client: live events, dropped connection, `Last-Event-ID` resume, replay buffer, resync |
| [`websocket`](src/main/java/com/sysdesign/realtime/websocket) | RFC 6455 accept key and frame encoding/decoding (masking, extended lengths) |
| [`fanout`](src/main/java/com/sysdesign/realtime/fanout) | Multi-node chat with and without a backplane; bounded outboxes and slow-consumer disconnects |

### Run it

From `02-networking-and-apis/`:

```bash
mvn test -pl websockets-and-sse
java -cp websockets-and-sse/target/classes com.sysdesign.realtime.RealtimeDemo
```

---

## 15. Interview Questions

1. **Polling vs long polling vs SSE vs WebSocket: how do you choose?**
   Rare updates with tolerable delay: polling. Server-to-client streams: SSE (simple, HTTP-native, auto-resume). Frequent two-way low-latency messages: WebSocket.

2. **How does a WebSocket connection start?**
   An HTTP/1.1 GET with `Upgrade: websocket` and a random key; the server answers `101` with `Sec-WebSocket-Accept = base64(SHA-1(key + GUID))`. Then both sides exchange frames over the same TCP connection.

3. **How do you scale WebSockets horizontally?**
   Stateless business logic, an L7 LB with least-connections, a pub/sub backplane to fan messages to the node holding each connection (or a user → node registry), and draining on deploy.

4. **How do you guarantee clients don't miss messages?**
   Event ids, a persisted or shared replay log, resume from the last id on reconnect, and a resync signal when the gap is too old, with the API as the source of truth.

5. **What happens when a client can't keep up?**
   A bounded per-connection buffer, then drop or conflate (latest value wins) or disconnect and resync. Never unbounded buffering.

6. **How do you design a chat system for 10M concurrent users?**
   A connection gateway tier (~100k connections per node, about 100 nodes), a session registry (user → gateway) in Redis, message service + storage (Cassandra or DynamoDB by conversation), fan-out via Kafka, ids for ordering and resume, and push notifications for offline users.

7. **How do you authenticate WebSockets?**
   At the handshake (cookie, or a short-lived token in the URL or first message), check `Origin`, then authorize every subscription and re-check when tokens expire.

8. **Why do WebSocket connections drop after exactly 60 seconds of silence?**
   An idle timeout on a load balancer or proxy (AWS ALB default 60 s). Send heartbeats (ping/pong or SSE comments) more often, or raise the timeout.

9. **SSE has a 6-connection limit per domain in browsers. How do you deal with it?**
   Serve over HTTP/2 (streams are multiplexed), or multiplex several logical channels over one SSE connection, or share one connection across tabs with a SharedWorker or BroadcastChannel.

10. **Where would you put WebSocket handling in a microservices architecture?**
    In a dedicated, thin real-time gateway that owns connections. Domain services publish events to a broker; the gateway subscribes and pushes to clients.

---

## 16. References

- RFC 6455 (The WebSocket Protocol), WHATWG HTML spec *Server-sent events*
- MDN Web Docs, *Using server-sent events* and *The WebSocket API*
- Spring Framework reference, *WebSockets* (STOMP, SockJS, broker relay) and *SseEmitter*
- Slack Engineering, *Real-time Messaging*; Discord blog, *How Discord Scaled Elixir to 5,000,000 Concurrent Users*
- Martin Kleppmann, *Designing Data-Intensive Applications*, ch. 11 (streams)
- High Performance Browser Networking (hpbn.co), chapters *WebSocket* and *Server-Sent Events*

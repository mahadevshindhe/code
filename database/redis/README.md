# Redis — Local Lab & Solution Architect Notes

Run Redis 8 locally in Docker and work through command-level examples for every major Redis feature:
data types, caching patterns, messaging, scripting, JSON, search, vectors, time series, security and operations.

```
redis/
├── docker-compose.yml        # Redis 8 + RedisInsight UI (+ optional replica)
├── docs/
│   └── redis-solution-architect-notes.md   # architecture notes
└── examples/                 # redis-cli command files (*.redis) + run.sh runner
```

## 1. Prerequisites

- Docker Desktop (running)
- Nothing else: `redis-cli` runs inside the container. If you want a GUI, RedisInsight is included.

## 2. Start Redis locally

```bash
cd database/redis
docker compose up -d
docker compose ps          # wait until redis shows "healthy" (~5s)
```

| Service      | Address                         |
|--------------|---------------------------------|
| Redis        | `redis://localhost:6379`        |
| RedisInsight | http://localhost:5540  (web UI) |

The `redis:8` image already contains JSON, the Query Engine (search + vectors), TimeSeries, probabilistic types and
Vector Sets, so you don't need Redis Stack. AOF persistence is on (`appendonly yes`), so data survives restarts.
There is **no password**: use this for local learning only.

To connect RedisInsight to Redis, open http://localhost:5540, choose **Add Redis database**, and enter host `redis`, port `6379`.
Use the host name `redis` because RedisInsight runs inside the compose network.

Stop / reset:

```bash
docker compose down        # stop, keep data
docker compose down -v     # stop and delete all data
docker exec redis redis-cli FLUSHALL   # wipe keys, keep container running
```

Optional read replica (for `21-replication.redis`):

```bash
docker compose --profile replication up -d     # adds redis-replica on localhost:6380
```

## 3. Run the examples

Each `examples/NN-*.redis` file is a list of plain Redis commands, one per line, with `#` comment lines that explain them.
Each file deletes its own keys first, so you can run the files in any order and as often as you like.

### Option A: run a whole file (prints every command followed by its reply)
`examples/` is mounted at `/examples` inside the container. `run.sh` sends the file through a single `redis-cli` session.
It prints each comment as a heading and each command as `> COMMAND`, with the reply underneath.

```bash
docker exec redis sh /examples/run.sh /examples/01-strings-keys.redis
docker exec redis sh /examples/run.sh /examples/05-sorted-sets.redis
```

> **Git Bash on Windows** rewrites `/examples/...` into a Windows path. Prefix the command with `MSYS_NO_PATHCONV=1`,
> or run it from PowerShell or cmd.

Run every example:

```bash
# bash / Git Bash
for f in examples/*.redis; do MSYS_NO_PATHCONV=1 docker exec redis sh /examples/run.sh /examples/$(basename $f); done
```
```powershell
# PowerShell
Get-ChildItem examples\*.redis | ForEach-Object { docker exec redis sh /examples/run.sh "/examples/$($_.Name)" }
```

### Option B: type or paste commands interactively
```bash
docker exec -it redis redis-cli
127.0.0.1:6379> ZADD lb:game 1500 alice 1200 bob
127.0.0.1:6379> ZRANGE lb:game 0 -1 REV WITHSCORES
```
Paste only command lines. `redis-cli` has no comment syntax, so a pasted `#` line returns `ERR unknown command '#'`.
`HELP <command>` and Tab completion work in the interactive shell.

### Option C: one command from your terminal
```bash
docker exec redis redis-cli HGETALL user:1001
```

### Option D: RedisInsight Workbench
Open http://localhost:5540, select the database, go to **Workbench**, paste command lines and run them.
The **Browser** tab shows keys by type, TTL and memory.

### Commands that need a second terminal
Some features push messages to a waiting client. The example file says what to start first:

| File | Second terminal |
|------|-----------------|
| `09-pubsub.redis` | `docker exec -it redis redis-cli SUBSCRIBE notifications` |
| `18-keyspace-notifications-client-cache.redis` | `docker exec -it redis redis-cli PSUBSCRIBE "__keyevent@0__:*"` |
| `10-transactions.redis` (WATCH abort demo) | `docker exec -it redis redis-cli SET inventory:sku1 99` between WATCH and EXEC |
| `19-security-acl.redis` | `docker exec -it redis redis-cli --user app_ro --pass ro_secret` |

## 4. Examples index

| File | Concepts |
|------|----------|
| `01-strings-keys.redis` | SET/GET, NX/XX/GET flags, MSET/MGET, INCR/DECR/INCRBYFLOAT, APPEND/GETRANGE, EX/PX/TTL/PERSIST/GETEX/GETDEL, TYPE, OBJECT ENCODING, RENAME/COPY/UNLINK, SCAN |
| `02-hashes.redis` | HSET/HGET/HMGET/HGETALL, HINCRBY, HSETNX, HRANDFIELD, HSCAN, cart pattern, per-field TTL (HEXPIRE/HTTL/HPERSIST), HGETDEL/HSETEX/HGETEX |
| `03-lists-queues.redis` | FIFO queue, LIFO stack, reliable queue with LMOVE, blocking BLPOP/BLMOVE, capped list with LTRIM, LINSERT/LSET/LPOS, LMPOP |
| `04-sets.redis` | SADD/SREM/SISMEMBER/SMISMEMBER, SINTER/SUNION/SDIFF (+STORE, SINTERCARD), SRANDMEMBER/SPOP/SMOVE, SSCAN |
| `05-sorted-sets.redis` | Leaderboard, ZINCRBY, ZRANK/ZREVRANK, GT/NX/CH flags, BYSCORE time windows, priority queue (ZPOPMIN/BZPOPMIN/ZMPOP), ZUNIONSTORE/ZINTER, BYLEX autocomplete |
| `06-bitmaps-hyperloglog-bitfield.redis` | Daily-active-users bitmaps, BITOP AND/OR, BITCOUNT/BITPOS, HyperLogLog unique counts + PFMERGE, BITFIELD with overflow control |
| `07-geospatial.redis` | GEOADD, GEODIST, GEOPOS, GEOHASH, GEOSEARCH by radius/box/member, GEOSEARCHSTORE |
| `08-streams.redis` | XADD with MAXLEN, XRANGE/XREAD, consumer groups, XREADGROUP, XPENDING, XAUTOCLAIM, XINFO, blocking reads, XTRIM |
| `09-pubsub.redis` | PUBLISH, pattern subscriptions, sharded SPUBLISH, PUBSUB introspection |
| `10-transactions.redis` | MULTI/EXEC, DISCARD, no rollback on runtime errors, WATCH optimistic locking |
| `11-lua-functions.redis` | EVAL with KEYS/ARGV, atomic conditional decrement, SCRIPT LOAD/EVALSHA, EVAL_RO, Redis Functions (FUNCTION LOAD/FCALL) |
| `12-patterns-cache-lock-ratelimit.redis` | Cache-aside + invalidation, session store, distributed lock with safe release (Lua and DELEX IFEQ), fixed and sliding-window rate limits, idempotency keys |
| `13-json.redis` | JSON.SET/GET with JSONPath, NUMINCRBY, ARRAPPEND/ARRINDEX, TOGGLE, MERGE, MGET/MSET |
| `14-search-query.redis` | FT.CREATE on JSON and Hash, TEXT/TAG/NUMERIC fields, full-text, prefix, fuzzy, negation, sort, FT.AGGREGATE group-by |
| `15-vector-search.redis` | Vector Sets (VADD/VSIM with filters, attributes), Query Engine HNSW vector index with KNN + metadata filter |
| `16-timeseries.redis` | TS.CREATE with retention and labels, compaction rules, TS.ADD/MADD, ranges with aggregation, TS.MGET/MRANGE by labels |
| `17-probabilistic.redis` | Bloom filter, Cuckoo filter, Count-Min Sketch, Top-K, t-digest percentiles |
| `18-keyspace-notifications-client-cache.redis` | Keyspace/keyevent notifications, client-side caching with CLIENT TRACKING |
| `19-security-acl.redis` | ACL SETUSER with key patterns and command categories, ACL DRYRUN, ACL LOG |
| `20-admin-persistence-performance.redis` | INFO sections, MEMORY USAGE/STATS/DOCTOR, eviction policies, RDB/AOF, SLOWLOG, LATENCY, `--bigkeys`/`--hotkeys`/benchmark |
| `21-replication.redis` | Primary/replica roles, read-only replicas, WAIT, WAITAOF (needs the `replication` profile) |

Some lines show an error on purpose, and the comment above each one explains it. For example, `WRONGTYPE` inside a transaction shows
there is no rollback, and `Index not found` appears on the first run of 14/15.

## 5. Architect notes

[docs/redis-solution-architect-notes.md](docs/redis-solution-architect-notes.md) covers when to use Redis and when not to,
data types and complexity, key design, caching strategies and failure modes, messaging choices, atomicity, locks,
the Query Engine, vectors, persistence, replication, Sentinel and Cluster, security, capacity planning, observability,
integration patterns and a decision checklist.

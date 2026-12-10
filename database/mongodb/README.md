# MongoDB — Local Lab & Solution Architect Notes

Run MongoDB locally in Docker and work through query examples covering every major MongoDB concept.

```
mongodb/
├── docker-compose.yml        # MongoDB 8.0 (single-node replica set) + mongo-express UI
├── docs/
│   └── mongodb-solution-architect-notes.md   # architecture notes
└── examples/                 # mongosh scripts, run in order (00 first)
```

## 1. Prerequisites

- Docker Desktop (running)
- Optional: [MongoDB Compass](https://www.mongodb.com/products/tools/compass), a GUI that includes a mongosh shell

## 2. Start MongoDB locally

```bash
cd database/mongodb
docker compose up -d
docker compose ps          # wait until mongodb shows "healthy" (~15s)
```

| Service       | URL / connection string                                   |
|---------------|-----------------------------------------------------------|
| MongoDB       | `mongodb://localhost:27017/?directConnection=true`        |
| mongo-express | http://localhost:8081  (web UI for browsing data)         |

MongoDB starts as the single-node replica set `rs0`, because transactions and change streams need a replica set.
The healthcheck sets up the replica set on first start. Auth is **off**: use this for local learning only.

Stop / reset:

```bash
docker compose down        # stop, keep data
docker compose down -v     # stop and delete all data
```

## 3. Run the examples

Run `00-seed.js` first, because the other scripts use its data. You can run it again at any time to reset the data.

### Option A: MongoDB Compass (UI)
1. Connect to `mongodb://localhost:27017/?directConnection=true`.
2. Open the **mongosh** panel at the bottom of the window.
3. Paste a whole file, or a single query, and press Enter. Every file starts with `use("<db>")`, so it switches to the right database itself.

### Option B: mongosh inside the container (no install needed)
The `examples/` folder is mounted at `/examples` inside the container.

```bash
# open an interactive shell
docker exec -it mongodb mongosh

# inside mongosh, run a whole file:
load("/examples/00-seed.js")
load("/examples/05-aggregation.js")
```

Run a file straight from your terminal:

```bash
docker exec mongodb mongosh --quiet --file /examples/00-seed.js
```

Note: `load()` and `--file` run a file without printing each result. To see the output of a query, paste it into the shell
(or wrap it in `printjson(...)`).

### Option C: mongo-express
http://localhost:8081 lets you browse databases, collections and documents, and run simple filters.
It can't run multi-statement scripts, so use Compass or mongosh for the examples.

## 4. Examples index

| File | Concepts |
|------|----------|
| `00-seed.js` | Sample `shop` database: customers, products, orders, reviews, employees, stores |
| `01-crud.js` | insertOne/Many (ordered/unordered), find, projection, sort/skip/limit, count, distinct, update/replace, upsert, findOneAndUpdate/Delete, delete, bulkWrite |
| `02-query-operators.js` | Comparison, logical, element, evaluation (`$regex`, `$expr`, `$mod`, `$jsonSchema`), array (`$all`, `$size`, `$elemMatch`), projection operators, collation, cursors |
| `03-update-operators.js` | `$set $unset $inc $mul $min $max $rename $currentDate`, `$push/$each/$sort/$slice`, `$addToSet $pull $pop`, positional `$`, `$[]`, `$[id]` + arrayFilters, pipeline updates |
| `04-indexes.js` | Single, compound (ESR rule), multikey, unique, partial, sparse, TTL, text, wildcard, hashed, 2dsphere, hidden, covered queries, explain, hint, `$indexStats` |
| `05-aggregation.js` | `$match $group $unwind $lookup` (simple + pipeline), expressions, `$facet $bucket $bucketAuto $sortByCount $graphLookup $setWindowFields $unionWith $replaceRoot $sample $out $merge`, allowDiskUse |
| `06-schema-validation.js` | `$jsonSchema` validator, validationLevel/Action, collMod, bypass, finding invalid docs |
| `07-data-modeling-patterns.js` | Embed vs reference, extended reference, subset, computed, bucket, outlier, attribute, polymorphic, schema versioning, tree patterns, many-to-many |
| `08-transactions-consistency.js` | Multi-document ACID transactions, write concern, read concern, read preference, causal consistency |
| `09-change-streams.js` | watch with filters, fullDocument, resume tokens, db/cluster streams, pre/post images |
| `10-text-geo-search.js` | `$text` search & scoring, `$near`, `$geoWithin`, `$geoNear` |
| `11-special-collections.js` | Time series, capped + tailable, views, on-demand materialized views, clustered collections |
| `12-security.js` | Users, built-in and custom roles, grant/revoke, password rotation |
| `13-replication-sharding-admin.js` | rs.status/conf, oplog, replication lag, sharding commands (reference), serverStatus, stats, currentOp, admin, backup tools |
| `14-performance.js` | Profiler, aggregation explain, COLLSCAN to IXSCAN, in-memory sort, keyset pagination, plan cache, maxTimeMS |

Run every example in one go (seed first):

```bash
for f in examples/*.js; do echo "== $f"; docker exec mongodb mongosh --quiet --file /$f || break; done
```

## 5. Architect notes

[docs/mongodb-solution-architect-notes.md](docs/mongodb-solution-architect-notes.md) covers architecture, data modeling,
indexing, replication, sharding, consistency, security, performance, operations, cloud (Atlas) and decision checklists.

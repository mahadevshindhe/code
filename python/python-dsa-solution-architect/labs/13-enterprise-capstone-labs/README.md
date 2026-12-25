# Level 13: enterprise capstone labs

| Lab | Builds on | Key decision |
|---|---|---|
| `api-rate-limiter` | Hash map, deque | Three algorithms behind one interface |
| `distributed-cache-simulator` | `HashRing`, `LRUCache` | Replicas trade capacity for fewer misses on failure |
| `log-analytics-engine` | Heap, hash map | Mergeable histograms instead of stored latencies |
| `service-dependency-analyzer` | SCC, BFS, topological sort | Reverse the graph to get the blast radius |
| `autocomplete-engine` | Trie | Top-k precomputed at every prefix |
| `duplicate-detection-engine` | `BloomFilter`, SQLite | The filter saves lookups, the disk decides |
| `workflow-scheduler` | DAG, priority queue, asyncio | Failures skip descendants, not siblings |
| `distributed-kv-store-simulator` | `HashRing`, Raft | Consistency over availability, per shard |
| `large-dataset-processor` | `external_sort`, heap | Sort-based aggregation keeps memory bounded |
| `in-memory-search-engine` | Inverted index, `Trie`, BM25 | Positions cost memory but allow phrases |

Three have a demo that needs no setup:

```powershell
python scripts/labs.py 13-enterprise-capstone-labs/log-analytics-engine/log_analytics.py data/sample/access.log
python scripts/labs.py 13-enterprise-capstone-labs/service-dependency-analyzer/dependency_analyzer.py data/sample/services.json
python scripts/labs.py 13-enterprise-capstone-labs/distributed-cache-simulator/cache_cluster.py
```

For the dataset processor, generate input first:

```powershell
python scripts/generate_data.py sales 200000
python scripts/labs.py 13-enterprise-capstone-labs/large-dataset-processor/dataset_processor.py data/generated/sales.csv region amount
```

## Choosing a rate limiter

| Algorithm | Memory per client | Bursts | Accuracy |
|---|---|---|---|
| Token bucket | O(1) | Allowed up to the limit | Can pass nearly twice the limit in one window |
| Sliding log | O(limit) | Allowed up to the limit | Exact |
| Sliding counter | O(1) | Allowed up to the limit | Approximate, assumes even spread |

## What production would add

| Lab | Main gap |
|---|---|
| Rate limiter | Shared atomic state, idle-key expiry, a choice between failing open and closed |
| Cache | TTLs, and request coalescing so one hot miss does not stampede the database |
| Log analytics | Late and out-of-order events, windowing, checkpoints |
| Dependency analyzer | Discovery from traces; hand-written maps go stale |
| Autocomplete | Score decay, filtering of offensive terms, typo tolerance |
| Duplicates | Expiry of old digests, partitioning by digest |
| Workflow | Durable state, timeouts, retry backoff |
| Key-value store | Durable log, snapshots, membership changes, resharding |
| Dataset processor | Parallel runs, compression, columnar formats |
| Search | Segments on disk, stemming, relevance evaluation |

Search the code for `shortcut:` to find each deliberate simplification beside the code it affects.

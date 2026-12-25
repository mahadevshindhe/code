# Choosing a structure

| Requirement | Start with | Lab | Reconsider when |
|---|---|---|---|
| Exact-key lookup | Hash table | 04 | Ranges or ordering are needed |
| Range queries on disk | B+ tree | 06 | Writes dominate (LSM tree) |
| Prefix lookup | Trie | 06 | Memory is tight (sorted array) |
| Next most urgent item | Heap | 06 | Priorities are few (one queue each) |
| "Definitely not present" | Bloom filter | 04 | Deletes are needed (cuckoo filter) |
| Distinct count at scale | HyperLogLog | 10 | The number is audited |
| Spread keys over changing nodes | Hash ring, rendezvous | 04, 11 | Keys are hot (replicate or split them) |
| Agreement among nodes | Raft | 11 | Conflicts can be merged (CRDT) |
| Find replica differences | Merkle tree | 11 | Changes are already logged |
| Data larger than memory | External merge sort | 05 | An engine such as DuckDB fits |

## Questions to ask first

1. What is the read/write ratio, and which operation has the latency target?
2. How large does it get, and does it fit in memory on one machine?
3. What happens when it is full, slow or wrong: refuse, shed, degrade or lie?
4. Is stale or approximate data acceptable, and who decides?
5. Can a managed product do it? The labs teach how to evaluate one, not how to replace it.

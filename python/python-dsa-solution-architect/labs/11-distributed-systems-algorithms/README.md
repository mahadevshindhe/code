# Level 11: distributed-systems algorithms

Everything here is a deterministic simulation: no threads, sockets or real time.

| Module | Guarantees | Costs or limits |
|---|---|---|
| `clocks-and-ordering` | Lamport: consistent order. Vector: exact causality. Hybrid: causal and near wall time | Vector clocks grow with the number of nodes |
| `consensus-raft-paxos` | One agreed log or value while a majority is up | A majority round trip per write; 2f+1 nodes tolerate f failures |
| `leader-election` | Bully: a leader. Lease with fencing: a *safe* leader | Bully splits under partition |
| `consistent-hashing` | Rendezvous, jump hash, bounded loads | See the comparison below |
| `quorums-and-replication` | R + W > N: reads overlap the latest write | Not linearizable by itself |
| `crdts-and-merkle-trees` | Convergence without coordination; cheap diffs | Metadata growth, no global invariants |
| `gossip-and-failure-detection` | Spread in O(log n) rounds; adaptive suspicion | Eventual only |

**Placement.** Ring (level 4): flexible, moderate memory. Rendezvous: best balance, O(n) lookup,
small clusters. Jump: no memory, but only the last bucket can be removed.

**What to watch.**
- *Timeout means unknown.* A write that timed out may have succeeded. `RaftCluster.execute` raises
  `TimeoutError` for this, so retries need idempotency keys.
- *A lock is not enough.* A paused holder can wake after its lease expires; only the storage
  checking a fencing token stops its write.
- *Commit rule.* A Raft leader counts replicas only for entries of its own term, otherwise a
  committed entry could be overwritten (paper, section 5.4.2).
- *Four nodes tolerate no more failures than three.* Use odd cluster sizes.

`test_raft_safety_under_random_faults` injects crashes and partitions and checks that there is one
leader per term, that histories never diverge, and that confirmed commands survive.

**Enterprise scenario.** A payments ledger needs consensus: refusing a request beats
double-spending. A shopping cart suits a CRDT: accept every write and merge later. Choose per data
set, not per company.

## Exercises (`exercises/distributed_solutions.py`)

1. Given sibling versions with vector clocks, keep only the genuine conflicts.
2. Compute availability for N=3 with quorum 2 at 99% per node. When is independence a bad
   assumption?
3. Sync two replicas while inspecting only the buckets whose hashes differ.

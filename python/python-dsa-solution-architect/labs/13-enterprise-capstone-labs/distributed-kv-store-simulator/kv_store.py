"""Sharded, replicated key-value store: a hash ring picks the shard, Raft replicates it."""

from hash_ring import HashRing
from raft import RaftCluster


class _Table:
    """State machine replicated by one shard."""

    def __init__(self) -> None:
        self.data: dict[str, str] = {}

    def apply(self, command: tuple[str, str, str]) -> None:
        operation, key, value = command
        if operation == "put":
            self.data[key] = value
        elif operation == "delete":
            self.data.pop(key, None)
        # "read" changes nothing: it only marks a position in the log


class KeyValueStore:
    """CP by design: a shard without a majority refuses requests rather than serve stale data.

    Shards fail independently. Operations raise TimeoutError when a shard is unavailable; a
    timed-out write may still take effect. There are no cross-shard transactions (that takes
    two-phase commit or sagas) and no resharding.
    """

    def __init__(self, shards: int = 3, replicas: int = 3, seed: int = 0) -> None:
        if shards < 1 or replicas < 1:
            raise ValueError("shards and replicas must be at least 1")
        self.shards = {
            f"shard-{s}": RaftCluster(
                [f"shard-{s}/replica-{r}" for r in range(replicas)], _Table, seed + s
            )
            for s in range(shards)
        }
        self._ring = HashRing(list(self.shards))

    def shard_for(self, key: str) -> str:
        return self._ring.node_for(key)

    def _execute(self, operation: str, key: str, value: str = "") -> _Table:
        shard = self.shards[self.shard_for(key)]
        return shard.execute((operation, key, value)).machine

    def put(self, key: str, value: str) -> None:
        self._execute("put", key, value)

    def delete(self, key: str) -> None:
        self._execute("delete", key)

    def get(self, key: str) -> str | None:
        """Linearizable read: going through the log proves this leader is still current.

        Real systems avoid that write with ReadIndex or leader leases.
        """
        return self._execute("read", key).data.get(key)

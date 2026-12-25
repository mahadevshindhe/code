"""A hash that agrees across processes and machines."""

from hashlib import blake2b


def stable_hash(key: str | bytes, seed: int = 0) -> int:
    """Return a uniform 64-bit hash.

    Built-in ``hash(str)`` is salted per process, so it must never decide data placement.
    Different seeds give independent hash functions.
    """
    data = key.encode() if isinstance(key, str) else key
    digest = blake2b(data, digest_size=8, salt=seed.to_bytes(16, "big")).digest()
    return int.from_bytes(digest, "big")

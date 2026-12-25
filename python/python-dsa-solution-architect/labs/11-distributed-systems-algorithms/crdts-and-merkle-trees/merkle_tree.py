"""Merkle trees: compare or prove large datasets by exchanging a few hashes."""

from collections.abc import Mapping, Sequence
from hashlib import sha256

from stable_hash import stable_hash

Proof = list[tuple[bool, bytes]]  # (sibling is on the left, sibling hash)


def _leaf(data: bytes) -> bytes:
    # distinct prefixes stop an inner node from being passed off as a leaf (RFC 6962)
    return sha256(b"\0" + data).digest()


def _parent(left: bytes, right: bytes) -> bytes:
    return sha256(b"\1" + left + right).digest()


class MerkleTree:
    """Build O(n), proof O(log n). Unpaired nodes are promoted unchanged, not duplicated."""

    def __init__(self, blocks: Sequence[bytes]) -> None:
        if not blocks:
            raise ValueError("need at least one block")
        self.levels = [[_leaf(block) for block in blocks]]
        while len(level := self.levels[-1]) > 1:
            self.levels.append(
                [
                    _parent(*level[i : i + 2]) if i + 1 < len(level) else level[i]
                    for i in range(0, len(level), 2)
                ]
            )

    @property
    def root(self) -> bytes:
        return self.levels[-1][0]

    def proof(self, index: int) -> Proof:
        """Sibling hashes that link one block to the root."""
        if not 0 <= index < len(self.levels[0]):
            raise IndexError("block index out of range")
        path: Proof = []
        for level in self.levels[:-1]:
            sibling = index ^ 1
            if sibling < len(level):
                path.append((sibling < index, level[sibling]))
            index //= 2
        return path


def verify(block: bytes, proof: Proof, root: bytes) -> bool:
    """Check membership knowing only the trusted root."""
    current = _leaf(block)
    for sibling_on_left, sibling in proof:
        current = _parent(sibling, current) if sibling_on_left else _parent(current, sibling)
    return current == root


def differing_leaves(a: MerkleTree, b: MerkleTree) -> list[int]:
    """Indexes of differing blocks, descending only into subtrees whose hashes differ."""
    if len(a.levels[0]) != len(b.levels[0]):
        raise ValueError("trees must have the same number of blocks")
    suspects = [0] if a.root != b.root else []
    for depth in range(len(a.levels) - 2, -1, -1):
        left, right = a.levels[depth], b.levels[depth]
        children = (c for i in suspects for c in (2 * i, 2 * i + 1) if c < len(left))
        suspects = [c for c in children if left[c] != right[c]]
    return suspects


def bucket_tree(data: Mapping[str, str], buckets: int = 64) -> MerkleTree:
    """Hash a key-value replica into fixed buckets, as anti-entropy repair does."""
    contents: list[list[tuple[str, str]]] = [[] for _ in range(buckets)]
    for item in sorted(data.items()):
        contents[stable_hash(item[0]) % buckets].append(item)
    return MerkleTree([repr(bucket).encode() for bucket in contents])

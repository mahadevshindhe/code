"""Exact duplicate detection for event streams, with a Bloom filter sparing the disk."""

import sqlite3
from hashlib import sha256
from pathlib import Path
from types import TracebackType

from bloom_filter import BloomFilter


class DuplicateDetector:
    """Bloom filter in memory, digests in SQLite.

    A Bloom miss proves the record is new, so no lookup is needed. A Bloom hit is confirmed on
    disk, so false positives cost time but never drop a record. The filter is rebuilt from disk
    on open.
    """

    def __init__(self, database: Path | str, expected_records: int) -> None:
        self._bloom = BloomFilter(expected_records)
        self._db = sqlite3.connect(database)
        # WAL with NORMAL skips the fsync per commit: a power cut can forget the last few records
        # (readmitting them once) but cannot corrupt the database
        self._db.execute("PRAGMA journal_mode = WAL")
        self._db.execute("PRAGMA synchronous = NORMAL")
        self._db.execute("CREATE TABLE IF NOT EXISTS seen (digest BLOB PRIMARY KEY) WITHOUT ROWID")
        self.lookups = 0
        for (digest,) in self._db.execute("SELECT digest FROM seen"):
            self._bloom.add(digest)

    def __enter__(self) -> "DuplicateDetector":
        return self

    def __exit__(
        self,
        exc_type: type[BaseException] | None,
        exc: BaseException | None,
        traceback: TracebackType | None,
    ) -> None:
        self._db.close()

    def is_duplicate(self, record: bytes) -> bool:
        """Return whether the record was seen before, and remember it if not.

        shortcut: one commit per record; batch commits when throughput matters.
        """
        digest = sha256(record).digest()
        if digest in self._bloom:
            self.lookups += 1
            query = "SELECT 1 FROM seen WHERE digest = ?"
            if self._db.execute(query, (digest,)).fetchone():
                return True
        with self._db:
            self._db.execute("INSERT INTO seen VALUES (?)", (digest,))
        self._bloom.add(digest)
        return False

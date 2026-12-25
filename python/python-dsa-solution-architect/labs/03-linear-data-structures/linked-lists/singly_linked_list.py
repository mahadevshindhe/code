"""Singly linked list and the pointer techniques built on it."""

from collections.abc import Iterable, Iterator
from dataclasses import dataclass
from typing import Generic, TypeVar

T = TypeVar("T")


@dataclass(slots=True, eq=False)
class Node(Generic[T]):
    value: T
    next: "Node[T] | None" = None


def from_iterable(items: Iterable[T]) -> Node[T] | None:
    """Build a list in input order. O(n)."""
    head: Node[T] | None = None
    tail: Node[T] | None = None
    for item in items:
        node = Node(item)
        if tail is None:
            head = node
        else:
            tail.next = node
        tail = node
    return head


def iterate(head: Node[T] | None) -> Iterator[T]:
    """Yield values; does not terminate on a cyclic list."""
    while head is not None:
        yield head.value
        head = head.next


def reverse(head: Node[T] | None) -> Node[T] | None:
    """Reverse in place. O(n) time, O(1) space."""
    previous: Node[T] | None = None
    while head is not None:
        head.next, previous, head = previous, head, head.next
    return previous


def cycle_start(head: Node[T] | None) -> Node[T] | None:
    """Floyd's algorithm: return where a cycle begins, or None. O(n) time, O(1) space."""
    slow = fast = head
    while fast is not None and fast.next is not None:
        assert slow is not None
        slow, fast = slow.next, fast.next.next
        if slow is fast:
            # head->start and meeting->start are the same distance modulo the cycle length
            while head is not slow:
                assert head is not None and slow is not None
                head, slow = head.next, slow.next
            return head
    return None

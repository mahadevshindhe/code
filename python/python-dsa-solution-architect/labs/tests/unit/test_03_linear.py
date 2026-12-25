import random
from collections import OrderedDict, deque

import pytest
from dynamic_array import DynamicArray
from linear_solutions import days_until_warmer, evaluate_rpn, is_balanced
from lru_cache import LRUCache
from singly_linked_list import cycle_start, from_iterable, iterate, reverse
from stacks_and_queues import MinStack, RingBuffer, TwoStackQueue, sliding_window_max
from string_algorithms import (
    are_anagrams,
    longest_palindrome,
    run_length_decode,
    run_length_encode,
)


def test_dynamic_array_matches_list() -> None:
    rng = random.Random(1)
    array: DynamicArray[int] = DynamicArray()
    model: list[int] = []
    for step in range(3_000):
        if model and rng.random() < 0.5 + 0.2 * (step > 1_500):
            index = rng.randrange(-len(model), len(model))
            assert array.pop(index) == model.pop(index)
        else:
            index = rng.randint(0, len(model))
            array.insert(index, step)
            model.insert(index, step)
        assert len(array) == len(model)
        assert array.capacity <= max(2, 4 * len(model))
    assert list(array) == model
    array.append(7)
    array[-1] = 8
    assert array[-1] == 8


def test_dynamic_array_bounds() -> None:
    array = DynamicArray([1])
    for bad in (1, -2):
        with pytest.raises(IndexError):
            array[bad]
    array.pop()
    with pytest.raises(IndexError):
        array.pop()


def test_strings() -> None:
    assert are_anagrams("listen", "silent") and not are_anagrams("aab", "abb")
    for text in ("", "a", "aaabcc"):
        assert run_length_decode(run_length_encode(text)) == text
    assert longest_palindrome("forgeeksskeegfor") == "geeksskeeg"
    assert longest_palindrome("abcba!") == "abcba"
    assert longest_palindrome("") == ""


@pytest.mark.parametrize("values", [[], [1], [1, 2, 3]])
def test_linked_list_reverse(values: list[int]) -> None:
    assert list(iterate(reverse(from_iterable(values)))) == values[::-1]


def test_cycle_start() -> None:
    for length, target in ((1, 0), (5, 0), (5, 2), (5, 4)):
        head = from_iterable(range(length))
        nodes = []
        node = head
        while node:
            nodes.append(node)
            node = node.next
        assert cycle_start(head) is None
        nodes[-1].next = nodes[target]
        assert cycle_start(head) is nodes[target]
    assert cycle_start(None) is None


def test_lru_cache_matches_model() -> None:
    rng = random.Random(2)
    cache: LRUCache[int, int] = LRUCache(5)
    model: OrderedDict[int, int] = OrderedDict()
    for step in range(3_000):
        key = rng.randrange(10)
        action = rng.random()
        if action < 0.45:
            assert cache.get(key) == model.get(key)
            if key in model:
                model.move_to_end(key)
        elif action < 0.9:
            expected = None
            if key not in model and len(model) == 5:
                expected = model.popitem(last=False)[0]
            model[key] = step
            model.move_to_end(key)
            assert cache.put(key, step) == expected
        else:
            assert cache.remove(key) == (model.pop(key, None) is not None)
        assert len(cache) == len(model)
    with pytest.raises(ValueError):
        LRUCache(0)


def test_min_stack() -> None:
    stack: MinStack[int] = MinStack()
    for value in (3, 1, 1, 2):
        stack.push(value)
    lows = []
    while len(stack):
        lows.append(stack.minimum())
        stack.pop()
    assert lows == [1, 1, 1, 3]
    with pytest.raises(IndexError):
        stack.pop()


def test_queues_match_deque() -> None:
    rng = random.Random(3)
    ring: RingBuffer[int] = RingBuffer(4)
    two: TwoStackQueue[int] = TwoStackQueue()
    ring_model: deque[int] = deque()
    two_model: deque[int] = deque()
    for step in range(1_000):
        if rng.random() < 0.5:
            accepted = ring.put(step)
            assert accepted == (len(ring_model) < 4)
            if accepted:
                ring_model.append(step)
            two.enqueue(step)
            two_model.append(step)
        else:
            if ring_model:
                assert ring.get() == ring_model.popleft()
            if two_model:
                assert two.dequeue() == two_model.popleft()
        assert (len(ring), len(two)) == (len(ring_model), len(two_model))
    with pytest.raises(IndexError):
        RingBuffer[int](1).get()
    with pytest.raises(IndexError):
        TwoStackQueue[int]().dequeue()


def test_sliding_window_max() -> None:
    values = [random.Random(4).randrange(20) for _ in range(100)]
    for window in (1, 3, 100):
        expected = [max(values[i : i + window]) for i in range(len(values) - window + 1)]
        assert list(sliding_window_max(values, window)) == expected
    assert list(sliding_window_max([1], 2)) == []


def test_exercises() -> None:
    assert is_balanced("f(a[0], {x})") and is_balanced("")
    assert not is_balanced("(]") and not is_balanced("(") and not is_balanced(")")
    assert evaluate_rpn("2 1 + 3 *".split()) == 9
    assert evaluate_rpn("7 2 -".split()) == 5
    for bad in ("+", "1 2", ""):
        with pytest.raises(ValueError):
            evaluate_rpn(bad.split())
    assert days_until_warmer([73, 74, 75, 71, 69, 72, 76, 73]) == [1, 1, 4, 2, 1, 1, 0, 0]

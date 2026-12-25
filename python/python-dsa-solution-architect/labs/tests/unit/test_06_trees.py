import heapq
import math
import random
import statistics

import pytest
from avl_tree import AVLTree
from b_tree import BTree, _BNode
from binary_search_tree import BinarySearchTree, TreeNode, level_order, pre_order
from bplus_tree import BPlusTree
from heaps import IndexedHeap, MinHeap
from tree_solutions import RunningMedian, is_valid_bst, lowest_common_ancestor
from trie import Trie


def test_bst_matches_set() -> None:
    rng = random.Random(1)
    tree: BinarySearchTree[int] = BinarySearchTree()
    model: set[int] = set()
    for _ in range(4_000):
        value = rng.randrange(60)
        if rng.random() < 0.5:
            assert tree.add(value) == (value not in model)
            model.add(value)
        else:
            assert tree.remove(value) == (value in model)
            model.discard(value)
        assert (value in tree) == (value in model)
        assert list(tree) == sorted(model)
        assert is_valid_bst(tree.root)


def test_traversals_and_degenerate_depth() -> None:
    tree = BinarySearchTree([4, 2, 6, 1, 3])
    assert level_order(tree.root) == [[4], [2, 6], [1, 3]]
    assert list(pre_order(tree.root)) == [4, 2, 1, 3, 6]
    assert level_order(None) == []
    chain = BinarySearchTree(range(2_000))
    assert list(chain) == list(range(2_000))


def check_avl(tree: AVLTree[int]) -> None:
    def height(node: object) -> int:
        if node is None:
            return 0
        left, right = height(node.left), height(node.right)  # type: ignore[attr-defined]
        assert abs(left - right) <= 1
        assert node.height == 1 + max(left, right)  # type: ignore[attr-defined]
        return 1 + max(left, right)

    height(tree._root)


def test_avl_matches_set_and_stays_balanced() -> None:
    rng = random.Random(2)
    tree: AVLTree[int] = AVLTree()
    model: set[int] = set()
    for _ in range(3_000):
        value = rng.randrange(80)
        if value in model and rng.random() < 0.6:
            tree.remove(value)
            model.remove(value)
        else:
            tree.add(value)
            model.add(value)
        assert list(tree) == sorted(model)
        assert (value in tree) == (value in model)
        check_avl(tree)
    with pytest.raises(KeyError):
        tree.remove(-1)
    assert AVLTree(range(10_000)).height <= 1.44 * math.log2(10_000)


def check_b_tree(tree: BTree[int], t: int) -> None:
    depths = set()

    def walk(node: _BNode[int], depth: int) -> None:
        assert len(node.keys) <= 2 * t - 1
        assert node is tree._root or len(node.keys) >= t - 1
        if not node.children:
            depths.add(depth)
            return
        assert len(node.children) == len(node.keys) + 1
        for child in node.children:
            walk(child, depth + 1)

    walk(tree._root, 0)
    assert len(depths) == 1


@pytest.mark.parametrize("t", [2, 3, 5])
def test_b_tree_matches_set_and_keeps_invariants(t: int) -> None:
    rng = random.Random(t)
    tree: BTree[int] = BTree(t=t)
    model: set[int] = set()
    for step in range(3_000):
        value = rng.randrange(150)
        if value in model and rng.random() < (0.4 if step < 1_500 else 0.95):
            tree.remove(value)
            model.remove(value)
        else:
            tree.add(value)
            model.add(value)
        assert (value in tree) == (value in model)
        assert list(tree) == sorted(model)
        check_b_tree(tree, t)
    for value in list(model):
        tree.remove(value)
        check_b_tree(tree, t)
    assert list(tree) == []
    with pytest.raises(KeyError):
        tree.remove(1)


@pytest.mark.parametrize("max_keys", [3, 4, 7])
def test_bplus_tree_matches_dict(max_keys: int) -> None:
    rng = random.Random(max_keys)
    tree: BPlusTree[int, int] = BPlusTree(max_keys)
    model: dict[int, int] = {}
    for step in range(1_500):
        key = rng.randrange(800)
        tree.set(key, step)
        model[key] = step
    assert all(tree.get(key) == model.get(key) for key in range(-1, 801))
    for low, high in ((-5, 900), (100, 200), (300, 300), (795, 2_000)):
        expected = sorted((k, v) for k, v in model.items() if low <= k < high)
        assert list(tree.range(low, high)) == expected
    assert list(BPlusTree[int, int]().range(0, 9)) == []


def test_min_heap() -> None:
    values = random.Random(5).choices(range(100), k=300)
    heap = MinHeap(values[:150])
    for value in values[150:]:
        heap.push(value)
    assert heap.peek() == min(values)
    assert [heap.pop() for _ in values] == sorted(values)
    with pytest.raises(IndexError):
        heap.pop()


def test_indexed_heap_updates() -> None:
    rng = random.Random(6)
    heap: IndexedHeap[int, int] = IndexedHeap()
    model: dict[int, int] = {}
    for _ in range(3_000):
        if model and rng.random() < 0.3:
            key, priority = heap.pop_min()
            assert priority == min(model.values()) == model.pop(key)
        else:
            key, priority = rng.randrange(40), rng.randrange(1_000)
            heap.set(key, priority)
            model[key] = priority
        assert len(heap) == len(model)
        assert all((k in heap) == (k in model) for k in range(40))


def test_trie_matches_dict() -> None:
    rng = random.Random(7)
    trie: Trie[int] = Trie()
    model: dict[str, int] = {}
    for step in range(3_000):
        key = "".join(rng.choices("ab", k=rng.randrange(5)))
        if key in model and rng.random() < 0.5:
            del trie[key], model[key]
        else:
            trie[key] = model[key] = step
        assert len(trie) == len(model)
    for prefix in ("", "a", "ab", "zz"):
        expected = sorted((k, v) for k, v in model.items() if k.startswith(prefix))
        assert list(trie.items(prefix)) == expected
    for key in list(model):
        del trie[key]
    assert not trie._root.children  # everything was pruned
    for missing in ("a", ""):
        with pytest.raises(KeyError):
            del trie[missing]
        with pytest.raises(KeyError):
            trie[missing]


def test_trie_longest_prefix_routing() -> None:
    routes: Trie[str] = Trie()
    routes["/api"], routes["/api/orders"] = "default", "orders"
    assert routes.longest_prefix("/api/orders/7") == "/api/orders"
    assert routes.longest_prefix("/api/ord") == "/api"
    assert routes.longest_prefix("/web") is None


def test_exercises() -> None:
    invalid = TreeNode(5, TreeNode(3, None, TreeNode(6)), TreeNode(8))
    assert not is_valid_bst(invalid)
    root = BinarySearchTree([6, 2, 8, 0, 4, 3, 5]).root
    assert lowest_common_ancestor(root, 3, 5) == 4
    assert lowest_common_ancestor(root, 2, 4) == 2
    median = RunningMedian()
    seen: list[int] = []
    with pytest.raises(ValueError):
        median.median()
    for value in random.Random(8).choices(range(-50, 50), k=200):
        median.add(value)
        heapq.heappush(seen, value)
        assert median.median() == statistics.median(seen)

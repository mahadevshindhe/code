import gc
import sys
import timeit
import weakref

import pytest

from pylabs import lab08_performance as lab


class TestLRU:
    def test_eviction_order_and_stats(self):
        c = lab.LRUCache(2)
        c.put("a", 1); c.put("b", 2)
        assert c.get("a") == 1      # a is now most recent
        c.put("c", 3)               # evicts b
        assert "b" not in c and "a" in c and len(c) == 2
        assert c.get("b") is None and (c.hits, c.misses) == (1, 1)

    def test_put_existing_refreshes(self):
        c = lab.LRUCache(2)
        c.put("a", 1); c.put("b", 2); c.put("a", 10); c.put("c", 3)
        assert c.get("a") == 10 and "b" not in c

    def test_invalid_capacity(self):
        with pytest.raises(ValueError):
            lab.LRUCache(0)


class TestReferencesAndGC:
    def test_refcount_changes_with_references(self):
        obj = object()
        base = sys.getrefcount(obj)
        alias = obj
        assert sys.getrefcount(obj) == base + 1
        del alias
        assert sys.getrefcount(obj) == base

    def test_cycle_needs_cyclic_gc(self):
        class Box:
            pass
        a, b = Box(), Box()
        a.other, b.other = b, a
        probe = weakref.ref(a)
        del a, b
        assert probe() is not None, "refcounting alone can't free a cycle"
        gc.collect()
        assert probe() is None

    def test_weak_value_cache_does_not_keep_objects_alive(self):
        loads = []
        reg = lab.ImageRegistry(lambda n: loads.append(n) or lab.Image(n))
        img = reg.get("logo")
        assert reg.get("logo") is img and loads == ["logo"]
        del img
        gc.collect()
        assert len(reg) == 0
        reg.get("logo")
        assert loads == ["logo", "logo"]

    def test_weak_parent_links(self):
        root = lab.Node("root")
        child = root.add(lab.Node("child"))
        assert child.parent is root
        del root
        assert child.parent is None, "freed immediately by refcounting: no cycle"

    def test_weakref_finalize(self):
        events = []
        obj = lab.Image("x")
        weakref.finalize(obj, events.append, "finalized")
        del obj
        assert events == ["finalized"]


class TestMemory:
    def test_slots_use_less_memory(self):
        with_dict = lab.allocated_bytes(lambda: lab.PointDict(1.0, 2.0))
        with_slots = lab.allocated_bytes(lambda: lab.PointSlots(1.0, 2.0))
        print(f"\n10k objects: __dict__ {with_dict:,} B, __slots__ {with_slots:,} B")
        assert with_slots < with_dict

    def test_getsizeof_is_shallow(self):
        small = [0] * 10
        nested = [[0] * 10_000] + [0] * 9
        assert sys.getsizeof(small) == sys.getsizeof(nested), "only the outer list is measured"


class TestBytecodeAndProfiling:
    def test_dis_shows_local_vs_global_lookup(self):
        def uses_global():
            return len([])

        def uses_local(len=len):
            return len([])

        assert "LOAD_GLOBAL" in lab.opnames(uses_global)
        assert "LOAD_GLOBAL" not in lab.opnames(uses_local)

    def test_constant_folding(self):
        def f():
            return 24 * 60 * 60
        consts = f.__code__.co_consts
        assert 86400 in consts

    def test_profile_reports_hot_function(self):
        report = lab.profile_top(lambda: lab.dedupe_slow(list(range(500)) * 2))
        assert "dedupe_slow" in report and "function calls" in report

    def test_algorithmic_choice_beats_micro_tuning(self):
        data = list(range(2000)) * 2
        assert lab.dedupe_fast(data) == lab.dedupe_slow(data) == list(range(2000))
        slow = min(timeit.repeat(lambda: lab.dedupe_slow(data), number=1, repeat=3))
        fast = min(timeit.repeat(lambda: lab.dedupe_fast(data), number=1, repeat=3))
        print(f"\ndedupe 4000 ints: list scan {slow * 1e3:.1f} ms, dict.fromkeys {fast * 1e3:.2f} ms")
        assert fast * 10 < slow

    def test_join_equals_concat(self):
        parts = ["a"] * 1000
        assert lab.concat_fast(parts) == lab.concat_slow(parts)

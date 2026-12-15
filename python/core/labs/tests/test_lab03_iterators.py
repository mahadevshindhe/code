import gc
import itertools
import sys

import pytest

from pylabs import lab03_iterators as lab


class TestIteratorProtocol:
    def test_iterable_can_be_reused_iterator_cannot(self):
        c = lab.Countdown(3)
        assert list(c) == [3, 2, 1]
        assert list(c) == [3, 2, 1]
        it = iter(c)
        assert list(it) == [3, 2, 1]
        assert list(it) == [], "iterators are exhausted after one pass"

    def test_generator_function_equivalent(self):
        assert list(lab.countdown(3)) == list(lab.Countdown(3))
        g = lab.countdown(2)
        assert iter(g) is g
        assert next(g) == 2 and next(g) == 1
        with pytest.raises(StopIteration):
            next(g)

    def test_next_with_default(self):
        assert next(iter([]), "empty") == "empty"

    def test_for_loop_desugaring(self):
        it, seen = iter([1, 2]), []
        while True:
            try:
                seen.append(next(it))
            except StopIteration:
                break
        assert seen == [1, 2]


class TestLazyTools:
    def test_chunked(self):
        assert list(lab.chunked(range(7), 3)) == [(0, 1, 2), (3, 4, 5), (6,)]
        assert list(lab.chunked(range(7), 3)) == list(itertools.batched(range(7), 3))
        assert next(lab.chunked(itertools.count(), 2)) == (0, 1), "works on infinite input"
        with pytest.raises(ValueError):
            next(lab.chunked([], 0))

    def test_generator_body_runs_lazily(self):
        gen = lab.chunked([], 0)   # no ValueError yet: nothing runs until the first next()
        with pytest.raises(ValueError):
            next(gen)

    def test_sliding_window(self):
        assert list(lab.sliding_window("abcd", 2)) == [("a", "b"), ("b", "c"), ("c", "d")]
        assert list(lab.sliding_window([1], 3)) == []

    def test_flatten(self):
        assert list(lab.flatten([1, [2, (3, [4])], "ab"])) == [1, 2, 3, 4, "ab"]

    def test_generator_expression_memory_is_constant(self):
        as_list = [x for x in range(100_000)]
        as_gen = (x for x in range(100_000))
        assert sys.getsizeof(as_gen) < 500 < sys.getsizeof(as_list)

    def test_primes_infinite(self):
        assert list(itertools.islice(lab.primes(), 10)) == [2, 3, 5, 7, 11, 13, 17, 19, 23, 29]

    def test_unique_everseen_and_groupby(self):
        assert list(lab.unique_everseen("AAbBa", key=str.lower)) == ["A", "b"]
        assert lab.group_runs("aaabcc") == [("a", 3), ("b", 1), ("c", 2)]
        assert lab.group_runs("abab") == [("a", 1), ("b", 1), ("a", 1), ("b", 1)], "sort first to group all"

    def test_itertools_essentials(self):
        assert list(itertools.accumulate([1, 2, 3])) == [1, 3, 6]
        assert list(itertools.chain.from_iterable([[1], [2, 3]])) == [1, 2, 3]
        assert list(itertools.pairwise("abc")) == [("a", "b"), ("b", "c")]
        assert list(itertools.product("ab", repeat=2)) == [("a", "a"), ("a", "b"), ("b", "a"), ("b", "b")]
        assert list(itertools.takewhile(lambda x: x < 3, itertools.count())) == [0, 1, 2]
        a, b = itertools.tee(iter([1, 2]))
        assert list(a) == list(b) == [1, 2]


class TestPipeline:
    LINES = [
        "INFO api 12ms", "ERROR api 340ms", "ERROR db 90ms",
        "garbage line ERROR", "ERROR api 120ms", "ERROR db 400ms",
    ]

    def test_pipeline_result(self):
        assert lab.slowest_by_service(self.LINES) == {"api": 340, "db": 400}

    def test_pipeline_pulls_one_line_at_a_time(self):
        consumed = []

        def source():
            for line in self.LINES:
                consumed.append(line)
                yield line

        first = next(lab.parse(lab.grep(source(), "ERROR")))
        assert first["ms"] == 340
        assert len(consumed) == 2, "only as many lines read as needed for the first result"


class TestCoroutineGenerators:
    def test_send_and_return_value(self):
        avg = lab.running_average()
        assert next(avg) is None   # prime: run to the first yield
        assert avg.send(10) == 10
        assert avg.send(20) == 15
        with pytest.raises(StopIteration) as stop:
            avg.send(None)
        assert stop.value.value == 2

    def test_yield_from_forwards_send_and_captures_return(self):
        results = []
        d = lab.delegating_averager(results)
        next(d)
        d.send(1); d.send(3)
        with pytest.raises(StopIteration):
            d.send(None)
        assert results == [2]

    def test_throw_into_generator(self):
        avg = lab.running_average()
        next(avg)
        with pytest.raises(ValueError):
            avg.throw(ValueError("bad"))

    def test_finally_runs_on_close_and_on_gc(self):
        r1 = lab.Resource()
        g = lab.read_with_cleanup(r1, [1, 2, 3])
        next(g)
        g.close()                 # raises GeneratorExit inside the generator
        assert r1.closed

        r2 = lab.Resource()
        g = lab.read_with_cleanup(r2, [1, 2, 3])
        next(g)
        del g
        gc.collect()
        assert r2.closed, "CPython closes unreferenced generators; don't rely on it elsewhere"

    def test_stop_iteration_inside_generator_becomes_runtime_error(self):
        def bad():
            yield next(iter([]))   # PEP 479
        with pytest.raises(RuntimeError):
            list(bad())


class TestComprehensions:
    def test_comprehension_scope_does_not_leak(self):
        x = "outer"
        _ = [x for x in range(3)]
        assert x == "outer"

    def test_dict_set_and_nested(self):
        words = ["apple", "avocado", "banana"]
        assert {w[0]: len(w) for w in words} == {"a": 7, "b": 6}, "later keys overwrite"
        assert {len(w) for w in words} == {5, 6, 7}
        assert [(i, j) for i in range(2) for j in range(i)] == [(1, 0)]

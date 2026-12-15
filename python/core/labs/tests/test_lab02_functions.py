import inspect
from dataclasses import dataclass
from datetime import date, datetime
from decimal import Decimal

import pytest

from pylabs import lab02_functions as lab


class TestParameters:
    def test_positional_only_and_keyword_only(self):
        assert lab.clamp(15, lo=0, hi=10) == 10
        with pytest.raises(TypeError):
            lab.clamp(value=5, lo=0, hi=10)   # positional-only
        with pytest.raises(TypeError):
            lab.clamp(5, 0, 10)               # keyword-only

    def test_signature_introspection(self):
        params = inspect.signature(lab.clamp).parameters
        assert params["value"].kind is inspect.Parameter.POSITIONAL_ONLY
        assert params["lo"].kind is inspect.Parameter.KEYWORD_ONLY

    def test_mutable_default_is_shared_between_calls(self):
        lab.append_bad.__defaults__[0].clear()   # the shared list lives on the function object
        assert lab.append_bad(1) == [1]
        assert lab.append_bad(2) == [1, 2], "the default list was created once, at def time"
        assert lab.append_good(1) == [1]
        assert lab.append_good(2) == [2]

    def test_args_kwargs_unpacking(self):
        def f(*args, **kwargs):
            return args, kwargs
        assert f(*[1, 2], **{"a": 3}) == ((1, 2), {"a": 3})


class TestClosures:
    def test_counter_state_is_private_per_closure(self):
        c1, c2 = lab.make_counter(), lab.make_counter(10)
        assert [c1(), c1(), c2()] == [1, 2, 11]
        assert c1.__closure__[0].cell_contents == 2

    def test_late_binding(self):
        assert [f(10) for f in lab.multipliers_late_binding()] == [20, 20, 20]
        assert [f(10) for f in lab.multipliers_fixed()] == [0, 10, 20]

    def test_unbound_local_without_nonlocal(self):
        def outer():
            n = 0
            def inner():
                n += 1   # noqa: F823
            inner()
        with pytest.raises(UnboundLocalError):
            outer()


class TestDecorators:
    def test_retry_succeeds_after_failures_with_backoff(self):
        sleeps, calls = [], []

        @lab.retry(attempts=4, exceptions=(ConnectionError,), delay=0.1, sleep=sleeps.append)
        def flaky():
            """Docstring kept."""
            calls.append(1)
            if len(calls) < 3:
                raise ConnectionError
            return "ok"

        assert flaky() == "ok"
        assert sleeps == pytest.approx([0.1, 0.2])
        assert flaky.__name__ == "flaky" and flaky.__doc__ == "Docstring kept."
        assert flaky.__wrapped__ is not None

    def test_retry_reraises_last_error_and_ignores_other_exceptions(self):
        @lab.retry(attempts=2, exceptions=(ConnectionError,), sleep=lambda s: None)
        def always_down():
            raise ConnectionError("down")
        with pytest.raises(ConnectionError, match="down"):
            always_down()

        calls = []
        @lab.retry(attempts=5, exceptions=(ConnectionError,), sleep=lambda s: None)
        def bug():
            calls.append(1)
            raise KeyError
        with pytest.raises(KeyError):
            bug()
        assert len(calls) == 1, "non-retryable errors fail fast"

    def test_retry_validates_config_at_decoration_time(self):
        with pytest.raises(ValueError):
            lab.retry(attempts=0)

    def test_call_counter(self):
        @lab.call_counter
        def f(x):
            return x
        f(1); f(2)
        assert f.calls == 2

    def test_decorator_stacking_order(self):
        log = []
        def tag(name):
            def deco(fn):
                def wrapper():
                    log.append(name)
                    return fn()
                return wrapper
            return deco

        @tag("outer")
        @tag("inner")
        def g():
            log.append("body")
        g()
        assert log == ["outer", "inner", "body"]

    def test_class_based_memoize_on_function_and_method(self):
        calls = []

        @lab.memoize
        def square(x):
            calls.append(x)
            return x * x
        assert square(4) == square(4) == 16
        assert calls == [4]
        assert square.__name__ == "square"

        class Calc:
            @lab.memoize
            def double(self, x):
                return 2 * x
        assert Calc().double(3) == 6

    def test_lru_cache(self):
        lab.fib.cache_clear()
        assert lab.fib(80) == 23416728348467685
        assert lab.fib.cache_info().misses == 81


class TestSingleDispatch:
    def test_dispatch_by_type_including_union_and_subclass(self):
        @dataclass
        class Order:
            id: int
            total: Decimal
            placed: date

        payload = {"order": Order(1, Decimal("9.99"), date(2026, 1, 2)),
                   "at": datetime(2026, 1, 2, 3, 4), "tags": ("a",)}
        assert lab.dumps(payload) == (
            '{"at": "2026-01-02T03:04:00", "order": {"id": 1, "placed": "2026-01-02", '
            '"total": "9.99"}, "tags": ["a"]}')

    def test_unknown_type(self):
        with pytest.raises(TypeError):
            lab.to_jsonable(object())


class TestFunctionalTools:
    def test_compose(self):
        inc = lambda x: x + 1
        dbl = lambda x: x * 2
        assert lab.compose(inc, dbl)(5) == 11
        assert lab.compose()(5) == 5

    def test_partial(self):
        assert lab.timestamped()(datetime(2026, 12, 15)) == "2026-12-15"

    def test_functions_are_objects(self):
        def f():
            pass
        f.meta = "x"
        assert f.meta == "x" and callable(f) and f.__code__.co_name == "f"

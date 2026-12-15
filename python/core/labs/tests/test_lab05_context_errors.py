import contextlib
import os
import traceback

import pytest

from pylabs import lab05_context_errors as lab


class TestContextManagers:
    def test_timer_with_fake_clock_and_exception_propagates(self):
        ticks = iter([10.0, 12.5])
        with pytest.raises(RuntimeError):
            with lab.Timer(clock=lambda: next(ticks)) as t:
                raise RuntimeError
        assert t.elapsed == 2.5, "__exit__ ran even though the block raised"

    def test_temp_env_restores_on_success_and_error(self):
        os.environ["LAB05_A"] = "orig"
        os.environ.pop("LAB05_B", None)
        with pytest.raises(ZeroDivisionError):
            with lab.temp_env(LAB05_A="new", LAB05_B="added"):
                assert os.environ["LAB05_A"] == "new" and os.environ["LAB05_B"] == "added"
                1 / 0
        assert os.environ["LAB05_A"] == "orig"
        assert "LAB05_B" not in os.environ
        with lab.temp_env(LAB05_A=None):
            assert "LAB05_A" not in os.environ
        assert os.environ.pop("LAB05_A") == "orig"

    def test_transaction_commit_and_rollback(self):
        with lab.Transaction() as tx:
            pass
        assert tx.log == ["begin", "commit"]
        tx = lab.Transaction()
        with pytest.raises(KeyError):
            with tx:
                raise KeyError
        assert tx.log == ["begin", "rollback"]

    def test_exit_stack_closes_opened_resources_when_later_open_fails(self):
        closed = []

        class FakeFile:
            def __init__(self, name):
                self.name = name
            def __enter__(self):
                return self
            def __exit__(self, *exc):
                closed.append(self.name)
            def read(self):
                return self.name

        def opener(name):
            if name == "bad":
                raise FileNotFoundError(name)
            return FakeFile(name)

        assert lab.open_all(["a", "b"], opener) == ["a", "b"]
        assert closed == ["b", "a"], "LIFO cleanup"
        closed.clear()
        with pytest.raises(FileNotFoundError):
            lab.open_all(["a", "b", "bad"], opener)
        assert closed == ["b", "a"]

    def test_suppress_and_real_files(self, tmp_path):
        (tmp_path / "two.txt").write_text("2")
        assert lab.first_existing([str(tmp_path / "one.txt"), str(tmp_path / "two.txt")]) == "2"
        assert lab.first_existing([str(tmp_path / "none")]) is None

    def test_exit_returning_true_swallows(self):
        class Swallow:
            def __enter__(self): return self
            def __exit__(self, *exc): return True
        with Swallow():
            raise ValueError("gone")

    def test_closing_and_nullcontext(self):
        class Thing:
            closed = False
            def close(self): self.closed = True
        t = Thing()
        with contextlib.closing(t):
            pass
        assert t.closed
        with contextlib.nullcontext(42) as v:
            assert v == 42


class TestExceptions:
    def test_hierarchy(self):
        assert issubclass(lab.NotFound, lab.AppError)
        assert not issubclass(KeyboardInterrupt, Exception), "so `except Exception` won't eat Ctrl-C"

    def test_raise_from_sets_cause(self):
        with pytest.raises(lab.ConfigError) as info:
            lab.load_port("eighty")
        assert isinstance(info.value.__cause__, ValueError)
        text = "".join(traceback.format_exception(info.value))
        assert "The above exception was the direct cause" in text
        with pytest.raises(lab.ConfigError, match="range"):
            lab.load_port("70000")
        assert lab.load_port("8080") == 8080

    def test_from_none_suppresses_context(self):
        with pytest.raises(lab.NotFound) as info:
            lab.find_user({}, 7)
        assert info.value.__cause__ is None and info.value.__suppress_context__
        assert info.value.key == 7 and str(info.value) == "user 7 not found"

    def test_implicit_context_chaining(self):
        try:
            try:
                1 / 0
            except ZeroDivisionError:
                raise KeyError("while handling")
        except KeyError as e:
            assert isinstance(e.__context__, ZeroDivisionError)

    def test_else_finally_order(self):
        assert lab.safe_divide(6, 3) == (2.0, ["else", "finally"])
        assert lab.safe_divide(1, 0) == (None, ["except", "finally"])

    def test_finally_return_overrides_exception(self):
        def f():
            try:
                raise ValueError
            finally:
                return "swallowed"   # noqa: B012 - shown because it's a trap (SyntaxWarning in 3.14)
        assert f() == "swallowed"

    def test_exception_group_collects_all_errors_with_notes(self):
        with pytest.raises(ExceptionGroup) as info:
            lab.validate(lab.SignUp("bad", 12, "x"))
        assert len(info.value.exceptions) == 3
        pw = info.value.exceptions[2]
        assert pw.__notes__ == ["hint: use at least 8 characters"]
        assert info.group_contains(lab.ValidationError)

    def test_except_star(self):
        assert lab.field_errors(lab.SignUp("bad", 30, "longenough")) == {"email": "email: missing @"}
        assert lab.field_errors(lab.SignUp("a@b", 30, "longenough")) == {}

    def test_except_star_splits_unhandled_types(self):
        handled = []
        with pytest.raises(ExceptionGroup) as info:
            try:
                raise ExceptionGroup("mixed", [ValueError(1), TypeError(2)])
            except* ValueError as g:
                handled.extend(g.exceptions)
        assert len(handled) == 1
        assert [type(e) for e in info.value.exceptions] == [TypeError], "the rest is re-raised"

    def test_exception_variable_is_deleted_after_except(self):
        try:
            raise ValueError
        except ValueError as err:
            pass
        with pytest.raises(UnboundLocalError):
            err  # noqa: F821 - deleted to break the traceback reference cycle

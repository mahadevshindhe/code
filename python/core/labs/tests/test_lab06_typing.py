import importlib.util
import subprocess
import sys
import typing
from pathlib import Path

import pytest

from pylabs import lab06_typing as lab


class TestGenerics:
    def test_stack(self):
        s = lab.Stack[int]().push(1).push(2)
        assert len(s) == 2 and list(s) == [2, 1] and s.peek() == 2
        assert s.pop() == 2
        with pytest.raises(IndexError):
            lab.Stack().pop()

    def test_generic_functions(self):
        assert lab.first([], default=0) == 0 and lab.first("ab") == "a"
        assert lab.swap((1, "x")) == ("x", 1)
        assert lab.minmax([3, 1, 2]) == (1, 3)
        with pytest.raises(ValueError):
            lab.minmax([])

    def test_pep695_creates_type_params_at_runtime(self):
        (t,) = lab.Stack.__type_params__
        assert isinstance(t, typing.TypeVar) and t.__name__ == "T"
        (k_bound,) = [p for p in lab.max_by.__type_params__ if p.__name__ == "K"]
        assert k_bound.__bound__ is lab.SupportsLessThan
        assert lab.JSON.__value__ is not None, "type aliases are lazily evaluated"

    def test_max_by_with_protocol_bound(self):
        assert lab.max_by(["aa", "b", "cccc"], key=len) == "cccc"
        with pytest.raises(ValueError):
            lab.max_by([], key=len)


class TestProtocolsAndDicts:
    def test_structural_repository(self):
        repo = lab.InMemoryUserRepo()
        repo.add(1, lab.User(1, "ann"))
        assert lab.rename(repo, 1, "anne").name == "anne"
        with pytest.raises(KeyError):
            lab.rename(repo, 2, "x")

    def test_typeddict_is_plain_dict_so_validate_at_boundary(self):
        p = lab.parse_user({"id": 1, "name": "a", "email": "a@x", "extra": True})
        assert p == {"id": 1, "name": "a", "email": "a@x"} and type(p) is dict
        with pytest.raises(ValueError):
            lab.parse_user({"id": "1", "name": "a"})
        assert lab.UserPayload.__required_keys__ == {"id", "name"}

    def test_hints_are_not_enforced_at_runtime(self):
        assert lab.add("a", "b") == "ab", "hints say int; Python doesn't care"

    def test_literal_overload_typeguard(self):
        assert lab.open_mode("r") == "read"
        assert lab.parse_number("2") == 2 and lab.parse_number("2", True) == 2.0
        assert lab.join_if_strings(["a", "b"]) == "a,b"
        assert lab.join_if_strings(["a", 1]) is None

    def test_paramspec_decorator_keeps_metadata(self):
        lab.add.calls.clear()
        assert lab.add(1, b=2) == 3
        assert lab.add.calls == ["add"] and lab.add.__name__ == "add"

    def test_annotations_are_evaluated_objects(self):
        (t,) = lab.first.__type_params__
        assert lab.first.__annotations__["return"] == t | None
        assert typing.get_type_hints(lab.parse_user)["return"] is lab.UserPayload

    def test_recursive_alias_function(self):
        assert lab.walk({"a": [1, {"b": []}]}) == 4
        assert lab.walk(3) == 0


@pytest.mark.skipif(importlib.util.find_spec("mypy") is None, reason="pip install mypy to run")
def test_module_passes_mypy_strict():
    src = Path(lab.__file__)
    result = subprocess.run([sys.executable, "-m", "mypy", "--strict", str(src)],
                            capture_output=True, text=True)
    assert result.returncode == 0, result.stdout

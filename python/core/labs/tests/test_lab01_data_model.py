import copy
import pickle
import random
import sys
from decimal import Decimal

import pytest

from pylabs.lab01_data_model import Deck, Money, Vector


class TestVector:
    def test_repr_round_trips_and_truncates_large_vectors(self):
        assert repr(Vector([3, 4])) == "Vector([3.0, 4.0])"
        assert eval(repr(Vector([1, 2])), {"Vector": Vector}) == Vector([1, 2])
        assert "..." in repr(Vector(range(100)))

    def test_sequence_protocol_and_slicing_returns_vector(self):
        v = Vector([1, 2, 3, 4])
        assert len(v) == 4
        assert list(v) == [1.0, 2.0, 3.0, 4.0]
        assert v[-1] == 4.0
        assert v[1:3] == Vector([2, 3])
        assert isinstance(v[1:3], Vector)

    def test_numeric_operators(self):
        v = Vector([3, 4])
        assert abs(v) == 5.0
        assert v + Vector([1, 1]) == Vector([4, 5])
        assert v * 2 == Vector([6, 8])
        assert 2 * v == Vector([6, 8]), "reflected __rmul__"
        assert v @ Vector([1, 1]) == 7.0
        assert -v == Vector([-3, -4])

    def test_truthiness(self):
        assert not Vector([0, 0])
        assert Vector([0, 1])

    def test_unsupported_operand_raises_type_error_via_not_implemented(self):
        with pytest.raises(TypeError):
            Vector([1]) + 1
        with pytest.raises(TypeError):
            Vector([1]) * "x"

    def test_eq_returning_not_implemented_falls_back_to_identity(self):
        assert (Vector([1, 2]) == (1.0, 2.0)) is False
        assert Vector([1, 2]) != [1, 2]

    def test_hash_consistent_with_eq(self):
        assert hash(Vector([1, 2])) == hash(Vector([1.0, 2.0]))
        assert len({Vector([1, 2]), Vector([1, 2]), Vector([2, 1])}) == 2

    def test_slots_forbid_new_attributes(self):
        v = Vector([1])
        with pytest.raises(AttributeError):
            v.extra = 1
        assert not hasattr(v, "__dict__")

    def test_format_spec_delegates_to_components(self):
        assert f"{Vector([1, 2.5]):.2f}" == "(1.00, 2.50)"

    def test_dimension_mismatch(self):
        with pytest.raises(ValueError):
            Vector([1, 2]) + Vector([1])
        with pytest.raises(ValueError):
            Vector([1, 2]) @ Vector([1])


class TestMoney:
    def test_value_equality_and_hashing(self):
        assert Money("10.00", "usd") == Money(Decimal("10.00"), "USD")
        assert {Money("1", "EUR"): "x"}[Money("1", "EUR")] == "x"

    def test_immutable(self):
        m = Money("5", "USD")
        with pytest.raises(AttributeError):
            m.amount = Decimal("6")
        with pytest.raises(AttributeError):
            del m.currency

    def test_decimal_avoids_float_error(self):
        assert 0.1 + 0.2 != 0.3
        assert Money("0.1", "USD") + Money("0.2", "USD") == Money("0.3", "USD")

    def test_currency_mismatch(self):
        with pytest.raises(ValueError):
            Money("1", "USD") + Money("1", "EUR")

    def test_ordering_and_sorting(self):
        assert sorted([Money("3", "USD"), Money("1", "USD")]) == [Money("1", "USD"), Money("3", "USD")]
        with pytest.raises(TypeError):
            Money("1", "USD") < Money("1", "EUR")

    def test_copy_and_pickle_work_despite_setattr_guard(self):
        m = Money("1", "USD")
        assert copy.copy(m) == m
        assert copy.deepcopy(m) == m
        assert pickle.loads(pickle.dumps(m)) == m


class TestIdentityAndMutability:
    def test_is_vs_eq(self):
        a = [1, 2]
        b = [1, 2]
        assert a == b and a is not b

    def test_aliasing_mutable_objects(self):
        grid = [[0] * 2] * 2   # the same inner list twice
        grid[0][0] = 1
        assert grid == [[1, 0], [1, 0]]
        fixed = [[0] * 2 for _ in range(2)]
        fixed[0][0] = 1
        assert fixed == [[1, 0], [0, 0]]

    def test_tuple_containing_list_is_not_hashable(self):
        t = (1, [2])
        with pytest.raises(TypeError):
            hash(t)

    def test_augmented_assignment_on_tuple_item_mutates_then_raises(self):
        t = (1, [2])
        with pytest.raises(TypeError):
            t[1] += [3]
        assert t == (1, [2, 3]), "the list was extended before the tuple assignment failed"

    def test_small_int_and_string_interning_is_an_implementation_detail(self):
        s = "".join(["hello", "_world"])
        assert s == "hello_world"
        assert sys.intern(s) is sys.intern("hello_world")

    def test_shallow_vs_deep_copy(self):
        original = {"tags": ["a"]}
        shallow = copy.copy(original)
        deep = copy.deepcopy(original)
        original["tags"].append("b")
        assert shallow["tags"] == ["a", "b"]
        assert deep["tags"] == ["a"]


class TestDeck:
    def test_len_and_getitem_give_iteration_and_membership(self):
        deck = Deck()
        assert len(deck) == 52
        assert deck[0] == ("2", "spades")
        assert ("A", "hearts") in deck
        assert next(reversed(deck)) == ("A", "hearts")
        assert random.choice(deck) in deck
        assert deck[:3] == [("2", "spades"), ("3", "spades"), ("4", "spades")]

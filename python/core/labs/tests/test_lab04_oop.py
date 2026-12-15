import dataclasses

import pytest

from pylabs import lab04_oop as lab


class TestDescriptors:
    def test_validation_on_init_and_assignment(self):
        p = lab.Product("pen", 1.5, 4)
        assert p.total == 6.0
        with pytest.raises(ValueError, match="price"):
            p.price = -1
        with pytest.raises(ValueError, match="name"):
            lab.Product("  ", 1, 1)

    def test_set_name_and_class_access(self):
        assert isinstance(lab.Product.price, lab.Positive)
        assert lab.Product.price.private_name == "_price"
        assert vars(lab.Product("pen", 1, 1)) == {"_name": "pen", "_price": 1, "_quantity": 1}

    def test_data_descriptor_beats_instance_dict(self):
        p = lab.Product("pen", 1, 1)
        p.__dict__["price"] = -100    # bypass: a data descriptor still wins on lookup
        assert p.price == 1

    def test_cached_property_computes_once_and_lives_in_instance_dict(self):
        p = lab.Product("pen", 2, 3)
        assert p.expensive_report == p.expensive_report == "pen: 6.00"
        assert p.report_calls == 1
        assert "expensive_report" in vars(p)
        del p.expensive_report           # invalidate
        _ = p.expensive_report
        assert p.report_calls == 2

    def test_functions_are_descriptors(self):
        t = lab.Temperature(0)
        plain = lab.Temperature.__dict__["is_freezing"].__get__(t)   # staticmethod.__get__ -> unbound function
        assert plain(-1)
        f = lambda self: self.celsius
        bound = f.__get__(t)            # a function's __get__ makes a bound method: that is how `self` arrives
        assert bound() == 0 and bound.__self__ is t
        method = lab.Temperature.__dict__["from_fahrenheit"].__get__(None, lab.Temperature)
        assert method.__self__ is lab.Temperature


class TestPropertiesAndMethods:
    def test_property_setter_validation(self):
        t = lab.Temperature(100)
        assert t.fahrenheit == 212
        with pytest.raises(ValueError):
            t.celsius = -300
        with pytest.raises(AttributeError):
            t.fahrenheit = 1   # read-only

    def test_classmethod_respects_subclass(self):
        class Kelvinish(lab.Temperature):
            pass
        assert type(Kelvinish.from_fahrenheit(32)) is Kelvinish
        assert Kelvinish.from_fahrenheit(212).celsius == pytest.approx(100)


class TestMRO:
    def test_cooperative_super_follows_mro(self):
        assert [c.__name__ for c in lab.Service.__mro__] == [
            "Service", "Loggable", "Cacheable", "Base", "object"]
        s = lab.Service("orders", log_level="DEBUG", ttl=5)
        assert s.trace == ["Base", "Cacheable", "Loggable", "Service"]
        assert (s.log_level, s.ttl) == ("DEBUG", 5)

    def test_unknown_kwarg_reaches_object_and_fails(self):
        with pytest.raises(TypeError):
            lab.Service("x", colour="red")

    def test_inconsistent_mro_rejected(self):
        class A: pass
        class B(A): pass
        with pytest.raises(TypeError, match="MRO"):
            type("C", (A, B), {})


class TestRegistrationAndMetaclasses:
    def test_init_subclass_registry(self):
        class CsvExporter(lab.Plugin, name="csv"):
            def __init__(self, sep=","):
                self.sep = sep

        assert lab.Plugin.registry["csv"] is CsvExporter
        assert lab.Plugin.create("csv", sep=";").sep == ";"
        with pytest.raises(TypeError, match="duplicate"):
            class Another(lab.Plugin, name="csv"):
                pass

    def test_singleton_metaclass(self):
        assert lab.AppConfig("prod") is lab.AppConfig("other")
        assert type(lab.AppConfig) is lab.SingletonMeta

    def test_fields_metaclass(self):
        class Point(lab.Record):
            x: int
            y: int
        p = Point(1, 2)
        assert Point._fields == ("x", "y") and (p.x, p.y) == (1, 2)
        with pytest.raises(TypeError):
            Point(1)

    def test_classes_are_objects_built_by_type(self):
        Dyn = type("Dyn", (), {"greet": lambda self: "hi"})
        assert Dyn().greet() == "hi" and type(Dyn) is type and isinstance(type, type)


class TestAbcAndProtocols:
    def test_abstract_class_cannot_be_instantiated(self):
        with pytest.raises(TypeError):
            lab.Shape()
        assert lab.Square(2).describe() == "Square with area 4.00"

    def test_protocol_structural_isinstance(self):
        c = lab.Connection()
        assert isinstance(c, lab.SupportsClose)
        assert not isinstance(object(), lab.SupportsClose)
        assert lab.close_all([c]) == 1 and c.closed

    def test_lazy_proxy_getattr(self):
        created = []
        proxy = lab.LazyProxy(lambda: created.append(1) or lab.Connection())
        assert created == []
        assert proxy.closed is False
        assert created == [1]


class TestDataclassesAndEnums:
    def test_frozen_ordered_slots_dataclass(self):
        v = lab.Version.parse("1.10.0")
        assert v > lab.Version(1, 9, 9), "tuple-style ordering, not string ordering"
        assert sorted(map(lab.Version.parse, ["1.2.0", "1.10.0", "1.9.0"]))[-1] == v
        with pytest.raises(dataclasses.FrozenInstanceError):
            v.major = 2
        assert dataclasses.replace(v, patch=1) == lab.Version(1, 10, 1)
        assert str(v) == "1.10.0" and {v: 1}[lab.Version(1, 10)] == 1

    def test_default_factory_post_init_and_field_options(self):
        a, b = lab.Order(1), lab.Order(2)
        a.items.append("x")
        assert b.items == []
        assert lab.Order(1, internal_note="a") == lab.Order(1, internal_note="b")
        assert "internal_note" not in repr(a)
        with pytest.raises(ValueError):
            lab.Order(1, discount=2)
        with pytest.raises(ValueError, match="mutable default"):
            @dataclasses.dataclass
            class Bad:
                xs: list = []

    def test_str_enum(self):
        assert lab.Status.PENDING == "pending" and lab.Status("shipped") is lab.Status.SHIPPED
        assert lab.Status.PENDING.can_move_to(lab.Status.SHIPPED)
        assert not lab.Status.PENDING.can_move_to(lab.Status.DELIVERED)

    def test_flag_enum(self):
        rw = lab.Permission.READ | lab.Permission.WRITE
        assert lab.Permission.READ in rw and lab.Permission.EXECUTE not in rw
        assert rw in lab.Permission.ALL

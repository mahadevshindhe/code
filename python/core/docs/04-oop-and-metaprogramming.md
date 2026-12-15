# Level 4 – Classes, descriptors and metaprogramming

Topics 31–42. Lab: [`lab04_oop.py`](../labs/pylabs/lab04_oop.py).

---

## 31. Classes and attribute lookup

`class C(Base): body` executes `body` in a fresh namespace, then calls the metaclass: `type("C", (Base,), namespace)`. Classes are objects built at runtime.

Lookup for `obj.attr` (`object.__getattribute__`):

1. A **data descriptor** (defines `__set__` or `__delete__`) found on `type(obj).__mro__` wins.
2. Otherwise `obj.__dict__["attr"]`.
3. Otherwise a non-data descriptor or plain class attribute from the MRO (functions are non-data descriptors, hence method binding).
4. Otherwise `__getattr__(name)`, if defined.
5. Otherwise `AttributeError`.

`__getattr__` runs only when lookup fails: good for delegation and lazy proxies (lab: `LazyProxy`). `__getattribute__` runs on **every** access: slow, and easy to recurse into by accident.

---

## 32. Class attributes vs instance attributes

```python
class Order:
    tax_rate = 0.18          # shared, on the class
    items = []               # BUG: shared mutable list across all instances
    def __init__(self):
        self.items = []      # per instance
```

Assigning `self.tax_rate = …` creates an instance attribute that **shadows** the class one. Reading `self.tax_rate` before that falls back to the class. Use `typing.ClassVar` to mark class-level constants so dataclasses and type checkers treat them correctly.

---

## 33. Properties

```python
@property
def celsius(self): return self._celsius
@celsius.setter
def celsius(self, v):
    if v < -273.15: raise ValueError(...)
    self._celsius = v
```

Start with plain public attributes. Python doesn't need Java-style getters and setters, because you can turn an attribute into a property later without changing callers. A property without a setter is read-only (`AttributeError` on assignment). Keep properties cheap: callers assume attribute access is fast.

---

## 34. Descriptors

A descriptor is any object with `__get__` (and optionally `__set__`, `__delete__`) stored as a **class** attribute. It's the mechanism behind properties, methods, `classmethod`, `staticmethod`, `__slots__`, `cached_property`, and ORM fields (Django, SQLAlchemy).

```python
class Positive:
    def __set_name__(self, owner, name):          # 3.6: learns its attribute name
        self.private_name = "_" + name
    def __get__(self, obj, objtype=None):
        return self if obj is None else getattr(obj, self.private_name)
    def __set__(self, obj, value):
        if value <= 0: raise ValueError(...)
        setattr(obj, self.private_name, value)

class Product:
    price = Positive()          # validation declared once, reused everywhere
```

Data descriptors beat the instance `__dict__`. In the lab, writing `p.__dict__["price"] = -100` doesn't change what `p.price` returns. Non-data descriptors (such as `cached_property`) lose to it, which is how `cached_property` stores its result and skips its own code on every later access.

---

## 35. Instance, class and static methods

- A function stored on a class becomes a **bound method** when looked up through an instance: `function.__get__(obj)` sets `__self__`. That's where `self` comes from.
- `@classmethod` binds to the class. Use it for **alternative constructors** (`Temperature.from_fahrenheit`), and use `cls(...)` so subclasses get instances of themselves.
- `@staticmethod` doesn't bind at all. It's a namespaced function, and often a module-level function is just as good.

---

## 36. Inheritance, MRO and `super()`

Python computes the **method resolution order** with C3 linearisation: children before parents, left-to-right order kept, each class once.

```python
class Service(Loggable, Cacheable): ...
Service.__mro__   # Service, Loggable, Cacheable, Base, object
```

`super()` means **"the next class in the MRO of `type(self)`"**, not "my parent". In a diamond, `Loggable`'s `super()` call goes to `Cacheable`, a sibling it has never heard of. Inconsistent hierarchies such as `class C(A, B)` where `B(A)` are rejected with `TypeError: … MRO`.

---

## 37. Mixins and cooperative multiple inheritance

Rules for classes that cooperate through `super()`:

1. **Every** class in the chain calls `super().__init__(**kwargs)`.
2. Each class takes its own keyword arguments and passes the rest on.
3. A root class (`Base`) ends the chain before `object`, which accepts no arguments. Unknown kwargs then surface as a `TypeError` (lab: `Service("x", colour="red")`).

Mixins are small, stateless capability classes (`JsonMixin`, `ReprMixin`). **Senior view:** prefer composition (`self.cache = Cache(...)`) once a mixin needs state or configuration. Deep inheritance trees are the most common source of "spooky" behaviour in Python codebases.

---

## 38. Abstract base classes

```python
class Shape(ABC):
    @abstractmethod
    def area(self) -> float: ...
    def describe(self): return f"... {self.area():.2f}"   # template method
```

- Instantiating a class with unimplemented abstract methods raises `TypeError`.
- `collections.abc` ABCs (`Mapping`, `Iterable`, `Sized`…) power `isinstance` checks and supply mixin methods.
- `ABC.register(SomeClass)` declares virtual subclasses without inheritance.

Use ABCs when you **own** the hierarchy and want to share implementation. Use Protocols for structural interfaces.

---

## 39. Protocols (structural subtyping)

```python
@runtime_checkable
class SupportsClose(Protocol):
    def close(self) -> None: ...

class Connection:            # no inheritance needed
    def close(self): ...
isinstance(Connection(), SupportsClose)   # True (checks method presence only, not signatures)
```

Protocols are duck typing that a type checker can verify. Define them on the **consumer** side ("what I need"), not the provider side, which mirrors Go interfaces. They're the idiomatic way to describe ports in a hexagonal architecture (lab09: `HttpClient`).

---

## 40. Data classes and their alternatives

```python
@dataclass(frozen=True, order=True, slots=True)   # slots=True: 3.10
class Version:
    major: int
    minor: int = 0
    patch: int = 0
```

| Option | Generates | Notes |
|---|---|---|
| `field(default_factory=list)` | a fresh default per instance | a mutable default like `xs: list = []` is rejected with `ValueError` |
| `__post_init__` | runs after `__init__` | validation, derived fields |
| `field(repr=False, compare=False)` | excludes a field | secrets, caches |
| `kw_only=True` (3.10) | keyword-only `__init__` | safer for many fields |
| `dataclasses.replace(v, patch=1)` | a modified copy | immutable updates |

Comparison: `NamedTuple` (immutable, *is* a tuple, so it unpacks and compares with plain tuples); `dataclass` (stdlib, flexible); `attrs` (more features, validators); **Pydantic** (parsing and validation at trust boundaries: JSON, env, HTTP).

---

## 41. Enums

```python
class Status(StrEnum):           # 3.11: members are str, so they serialise to JSON directly
    PENDING = auto()             # "pending"
class Permission(Flag):
    READ = auto(); WRITE = auto(); EXECUTE = auto()
    ALL = READ | WRITE | EXECUTE
```

Use `Enum` for closed sets, `IntEnum`/`StrEnum` when values cross process boundaries, and `Flag` for bit sets. Members are singletons, so compare with `is`. Use `@enum.unique` to forbid aliases. Pattern matching works well on enums (`case Status.PAID:`).

---

## 42. Metaprogramming: hooks, from least to most powerful

| Tool | Runs | Use it for |
|---|---|---|
| decorator (function/class) | once, at definition | wrap or modify one object |
| `__set_name__` | at class creation, per descriptor | descriptors that know their name |
| `__init_subclass__` (3.6) | when a subclass is created | registries, validating subclasses (lab: `Plugin`) |
| `__class_getitem__` | `C[int]` | generic containers |
| metaclass `__new__`/`__init__` | class creation | rewriting the namespace (ORMs, enum) |
| metaclass `__call__` | every instantiation | singletons, instance caching (lab: `SingletonMeta`) |
| `__prepare__` | before the body runs | custom namespace (e.g. ordered or duplicate-detecting) |

**Rule.** Reach for a metaclass last: two metaclasses in one hierarchy conflict, and readers find them opaque. `__init_subclass__` and class decorators cover about 90% of real needs. For singletons, a module-level instance is the Pythonic answer: modules are already singletons.

---

### Check yourself

1. Why can a `cached_property` value be overwritten by assigning to the instance, but a `property` value can't?
2. Draw the MRO for `class D(B, C)`, `B(A)`, `C(A)`. Where does `B`'s `super()` call go?
3. ABC or Protocol for a repository interface used by your domain layer? Why?
4. Name a problem solved by `__init_subclass__` that once needed a metaclass.

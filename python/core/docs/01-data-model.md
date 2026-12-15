# Level 1 – The Python data model

Topics 1–10. Goal: understand what a Python object is and how built-in syntax (`len`, `+`, `==`, `for`, `in`, `{}`) dispatches to special methods. Everything later in this track builds on it. Lab: [`lab01_data_model.py`](../labs/pylabs/lab01_data_model.py).

---

## 1. Everything is an object: identity, type, value

Every object has:

- **identity**: `id(obj)`, fixed for the object's lifetime (in CPython, its memory address);
- **type**: `type(obj)`, which decides which operations it supports, and is itself an object (`type(int) is type`);
- **value**: which may or may not be allowed to change (mutability).

Functions, classes, modules, code objects, tracebacks and `None` are all objects. You can pass them around, store them in dicts and attach attributes to them.

```python
def f(): ...
f.owner = "payments"          # functions accept attributes
handlers = {"csv": f}         # functions are values
type(f), type(type), type(None)   # function, type, NoneType
```

**Senior view.** "Everything is an object" is why plugin registries, dependency injection by passing callables, and decorators are trivial in Python, and why each attribute access costs a dictionary lookup.

---

## 2. Names, binding and references

Assignment **never copies**. It binds a name to an object. Variables are labels, not boxes.

```python
a = [1, 2]
b = a              # second label on the same list
b.append(3)
a                  # [1, 2, 3]
grid = [[0] * 3] * 3     # three references to ONE inner list
grid = [[0] * 3 for _ in range(3)]   # three distinct lists
```

Function arguments are passed by **assignment** (sometimes called *call by sharing*): the parameter is a new name bound to the caller's object. Mutating the object is visible to the caller. Rebinding the parameter is not.

**Pitfalls.** Aliased mutable state across objects (two services sharing one config dict); `[[]] * n`; `dict.fromkeys(keys, [])` (every key shares one list).

---

## 3. Mutability and hashability

| Immutable | Mutable |
|---|---|
| `int`, `float`, `complex`, `bool`, `str`, `bytes`, `tuple`, `frozenset`, `None`, `range` | `list`, `dict`, `set`, `bytearray`, most user classes |

- **Hashable** means `hash(x)` is stable for the object's lifetime and consistent with `==`. Only hashable objects can be dict keys or set members.
- A tuple is hashable only if everything in it is: `hash((1, [2]))` raises `TypeError`.
- Immutability is *shallow*: a tuple holding a list can still change.

```python
t = (1, [2])
t[1] += [3]   # TypeError: 'tuple' object does not support item assignment
t             # (1, [2, 3])  <- the list was extended *before* the failed store
```

That last line is a classic interview trap, and the lab tests it.

---

## 4. Equality vs identity, and interning

- `==` calls `__eq__`: value equality.
- `is` compares identity. Use it only for singletons: `None`, `True`/`False`, `NotImplemented`, `Ellipsis`, sentinels you create (`_MISSING = object()`).

CPython caches small ints (−5…256) and interns some strings (identifiers, compile-time constants). Since 3.12 many of these are **immortal** (PEP 683): their refcount never changes. All of this is an implementation detail: `x is 256` happens to work, `x is 257` may not, and since 3.8 the compiler warns about `is` with a literal.

```python
sys.intern(s)    # explicitly intern strings you compare very often (e.g. parsed symbols)
```

---

## 5. Special methods: how syntax dispatches

The interpreter turns syntax into special-method calls **looked up on the type, not the instance**:

| Syntax | Calls |
|---|---|
| `len(x)` | `type(x).__len__(x)` |
| `x + y` | `x.__add__(y)`, then `y.__radd__(x)` |
| `x[k]` / `x[k] = v` | `__getitem__` / `__setitem__` |
| `k in x` | `__contains__`, else iterate |
| `for i in x` | `__iter__`, else `__getitem__(0, 1, …)` until `IndexError` |
| `bool(x)` | `__bool__`, else `__len__`, else `True` |
| `f(…)` | `__call__` |
| `with x` | `__enter__` / `__exit__` |

```python
class Deck:                       # lab01
    def __len__(self): ...
    def __getitem__(self, i): ...
# for free: iteration, `in`, reversed(), slicing, random.choice()
```

**Senior view.** Implement protocols rather than inventing method names. Code that works with `len()`, `for` and `in` works with every library that expects sequences. Instance-level dunders (`obj.__len__ = …`) are ignored by the syntax. That's a deliberate speed optimization (type slots).

---

## 6. Representation: `__repr__`, `__str__`, `__format__`

- `__repr__`: unambiguous, for developers and logs. Ideally `eval(repr(x)) == x`. Always implement it.
- `__str__`: readable, for end users. Defaults to `__repr__`.
- `__format__(spec)`: powers `f"{v:.2f}"`. Delegate the spec to the components.

```python
f"{user!r}"   # forces repr in f-strings;  f"{x=}" prints "x=<repr>" (3.8+) for debugging
reprlib.repr(big_list)   # bounded repr: never dump a 10 MB list into a log line
```

---

## 7. Container and iteration protocols

`collections.abc` defines the protocols and gives mixin methods for free:

```python
from collections.abc import MutableMapping
class LowerDict(MutableMapping):     # implement 5 methods...
    def __init__(self): self._d = {}
    def __getitem__(self, k): return self._d[k.lower()]
    def __setitem__(self, k, v): self._d[k.lower()] = v
    def __delitem__(self, k): del self._d[k.lower()]
    def __iter__(self): return iter(self._d)
    def __len__(self): return len(self._d)
# ...get .get, .pop, .update, .setdefault, ==, `in`, keys/items/values for free
```

**Pitfall.** Subclassing `dict`/`list` directly: the C implementation's `update()`, `__init__` and `get()` *don't* call your overridden `__setitem__`/`__getitem__`. Subclass `collections.UserDict` or an ABC instead.

---

## 8. Numeric protocol, `NotImplemented`, and number types

Binary operators try the left operand, then the reflected method of the right:

```python
v * 3     # Vector.__mul__(v, 3)
3 * v     # int.__mul__(3, v) -> NotImplemented -> Vector.__rmul__(v, 3)
v += w    # __iadd__ if defined (in place), else v = v + w
```

Return `NotImplemented` (the singleton, not the exception `NotImplementedError`) for operand types you don't support. Python then tries the other side, and finally raises a clear `TypeError`. For `==` the fallback is identity comparison, so `Vector([1]) == (1,)` is `False`, not an error.

Number types: `int` has arbitrary precision. `float` is IEEE-754 binary64, so `0.1 + 0.2 != 0.3`. Use `decimal.Decimal` for money (construct it from **strings**), `fractions.Fraction` for exact rationals, and `math.isclose` for comparing floats.

---

## 9. The `__eq__`/`__hash__` contract, value objects, `__slots__`

Rules:

1. `a == b` ⇒ `hash(a) == hash(b)`.
2. Defining `__eq__` without `__hash__` sets `__hash__ = None`, which makes the class unhashable. That's correct for mutable objects.
3. Hash only immutable state. A key that changes after insertion is lost inside the dict.

```python
def __hash__(self): return hash((self.amount, self.currency))   # hash a tuple of the fields
```

`__slots__ = ("x", "y")` replaces the per-instance `__dict__` with fixed slots: about 35–40% less memory per object (the lab measures it), slightly faster attribute access, and no accidental attributes. Costs: no dynamic attributes, no `__weakref__` unless you list it, and every class in the hierarchy must declare slots to get the benefit. `@dataclass(slots=True)` does it for you.

---

## 10. Truthiness, copying and pickling

- Falsy: `None`, `False`, zero numbers, empty containers, and objects whose `__bool__` returns `False` or whose `__len__` returns 0. Write `if items:`, not `if len(items) > 0:`. Use `if x is None:` when 0 or `""` are valid values.
- `copy.copy` is shallow (a new outer object, shared children). `copy.deepcopy` recurses and handles cycles through its `memo` dict. `copy.replace(obj, **changes)` (3.13) works on dataclasses, namedtuples and anything that defines `__replace__`.
- Copy and pickle rebuild objects through `__reduce_ex__`, which by default restores state with `setattr`. **Lab finding:** an immutable class whose `__setattr__` raises breaks `copy.copy`, `deepcopy` and `pickle`. Fix it with `__reduce__` returning `(cls, args)`.

**Pitfalls.** `pickle.loads` on untrusted data is remote code execution (topic 102). `deepcopy` of large graphs is slow: prefer immutable data and structural sharing.

---

### Check yourself

1. Why does `3 * v` work if `Vector` defines only `__mul__` and `__rmul__ = __mul__`?
2. Why is an object with `__eq__` but no `__hash__` unusable as a dict key, and why is that the right default?
3. What does `for` fall back to when a class has `__getitem__` but no `__iter__`?
4. Why does `t[1] += [3]` both mutate and raise?

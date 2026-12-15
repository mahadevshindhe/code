"""Lab 10 - Structural pattern matching and a small interpreter (docs Level 10, topics 95-104).

Pipeline: text -> tokens (re + generator) -> AST (frozen dataclasses, recursive descent)
-> evaluate/simplify (match/case on class patterns).
"""
from __future__ import annotations

import math
import operator
import re
from collections.abc import Iterator, Mapping
from dataclasses import dataclass


# --- AST -------------------------------------------------------------------
@dataclass(frozen=True, slots=True)
class Num:
    value: float


@dataclass(frozen=True, slots=True)
class Var:
    name: str


@dataclass(frozen=True, slots=True)
class BinOp:
    op: str
    left: Expr
    right: Expr


@dataclass(frozen=True, slots=True)
class Neg:
    operand: Expr


@dataclass(frozen=True, slots=True)
class Call:
    func: str
    args: tuple[Expr, ...]


type Expr = Num | Var | BinOp | Neg | Call

OPS = {"+": operator.add, "-": operator.sub, "*": operator.mul, "/": operator.truediv, "^": operator.pow}
FUNCS = {"sqrt": math.sqrt, "max": max, "min": min, "abs": abs}


# --- tokenizer -------------------------------------------------------------
TOKEN = re.compile(r"\s*(?:(?P<num>\d+(?:\.\d+)?)|(?P<name>[A-Za-z_]\w*)|(?P<op>[-+*/^(),]))")


def tokenize(text: str) -> Iterator[tuple[str, str]]:
    pos = 0
    text = text.rstrip()
    while pos < len(text):
        m = TOKEN.match(text, pos)
        if not m:
            raise SyntaxError(f"unexpected character {text[pos]!r} at {pos}")
        pos = m.end()
        kind = m.lastgroup
        assert kind is not None
        yield kind, m[kind]


# --- parser (recursive descent; precedence: + - < * / < unary - < ^) -------------
class Parser:
    def __init__(self, text: str) -> None:
        self.tokens = list(tokenize(text))
        self.i = 0

    def peek(self) -> tuple[str, str] | None:
        return self.tokens[self.i] if self.i < len(self.tokens) else None

    def take(self, expected: str | None = None) -> tuple[str, str]:
        tok = self.peek()
        if tok is None or (expected is not None and tok[1] != expected):
            raise SyntaxError(f"expected {expected or 'token'}, got {tok}")
        self.i += 1
        return tok

    def parse(self) -> Expr:
        expr = self.expr()
        if self.peek() is not None:
            raise SyntaxError(f"unexpected {self.peek()}")
        return expr

    def expr(self) -> Expr:
        node = self.term()
        while (tok := self.peek()) and tok[1] in "+-":
            self.take()
            node = BinOp(tok[1], node, self.term())
        return node

    def term(self) -> Expr:
        node = self.unary()
        while (tok := self.peek()) and tok[1] in "*/":
            self.take()
            node = BinOp(tok[1], node, self.unary())
        return node

    def unary(self) -> Expr:
        if (tok := self.peek()) and tok[1] == "-":
            self.take()
            return Neg(self.unary())
        return self.power()

    def power(self) -> Expr:
        base = self.atom()
        if (tok := self.peek()) and tok[1] == "^":
            self.take()
            return BinOp("^", base, self.unary())   # right-associative: 2^3^2 == 2^(3^2)
        return base

    def atom(self) -> Expr:
        match self.take():
            case ("num", text):
                return Num(float(text))
            case ("name", name) if (tok := self.peek()) and tok[1] == "(":
                self.take("(")
                args = [] if self.peek() == ("op", ")") else [self.expr()]
                while self.peek() == ("op", ","):
                    self.take(",")
                    args.append(self.expr())
                self.take(")")
                return Call(name, tuple(args))
            case ("name", name):
                return Var(name)
            case ("op", "("):
                node = self.expr()
                self.take(")")
                return node
            case tok:
                raise SyntaxError(f"unexpected {tok}")


def parse(text: str) -> Expr:
    return Parser(text).parse()


# --- evaluation and simplification with match/case --------------------------
def evaluate(node: Expr, env: Mapping[str, float] | None = None) -> float:
    env = env or {}
    match node:
        case Num(value):
            return value
        case Var(name) if name in env:
            return env[name]
        case Var(name):
            raise NameError(f"undefined variable {name!r}")
        case Neg(operand):
            return -evaluate(operand, env)
        case BinOp("/", _, right) if evaluate(right, env) == 0:
            raise ZeroDivisionError("division by zero in expression")
        case BinOp(op, left, right):
            return OPS[op](evaluate(left, env), evaluate(right, env))
        case Call(func, args) if func in FUNCS:
            return FUNCS[func](*(evaluate(a, env) for a in args))
        case Call(func, _):
            raise NameError(f"unknown function {func!r}")
        case _:
            raise TypeError(f"not an expression: {node!r}")


def simplify(node: Expr) -> Expr:
    """Algebraic rewrites: class patterns nest, so the rules read like the maths."""
    match node:
        case BinOp(op, left, right):
            node = BinOp(op, simplify(left), simplify(right))
        case Neg(operand):
            node = Neg(simplify(operand))
    match node:
        case BinOp(op, Num(a), Num(b)) if op != "/" or b != 0:
            return Num(OPS[op](a, b))
        case BinOp("+", x, Num(0)) | BinOp("+", Num(0), x) | BinOp("-", x, Num(0)):
            return x
        case BinOp("*", x, Num(1)) | BinOp("*", Num(1), x) | BinOp("/", x, Num(1)) | BinOp("^", x, Num(1)):
            return x
        case BinOp("*", _, Num(0)) | BinOp("*", Num(0), _):
            return Num(0)
        case BinOp("^", _, Num(0)):
            return Num(1)
        case BinOp("-", x, y) if x == y:
            return Num(0)
        case Neg(Neg(x)):
            return x
        case Neg(Num(v)):
            return Num(-v)
        case _:
            return node


def to_text(node: Expr) -> str:
    match node:
        case Num(v):
            return str(int(v)) if v.is_integer() else str(v)
        case Var(name):
            return name
        case Neg(x):
            return f"-{to_text(x)}"
        case BinOp(op, l, r):
            return f"({to_text(l)} {op} {to_text(r)})"
        case Call(f, args):
            return f"{f}({', '.join(map(to_text, args))})"
    raise TypeError(node)


# --- matching untyped data: JSON events and command lines ---------------------
def handle_event(event: dict) -> str:
    match event:
        case {"type": "order", "status": "paid", "amount": float() | int() as amount} if amount >= 1000:
            return f"large payment {amount}"
        case {"type": "order", "status": "paid" | "refunded" as status, "id": oid}:
            return f"order {oid} {status}"
        case {"type": "user", "user": {"email": str(email), **rest}} if "@" in email:
            return f"user {email} ({len(rest)} extra fields)"
        case {"type": str(kind)}:
            return f"ignored {kind}"
        case _:
            return "invalid"


def run_command(line: str) -> str:
    match line.split():
        case []:
            return "empty"
        case ["quit" | "exit"]:
            return "bye"
        case ["go", ("north" | "south" | "east" | "west") as direction]:
            return f"going {direction}"
        case ["drop", *objects] if objects:
            return f"dropped {', '.join(objects)}"
        case ["calc", *expr]:
            return to_text(Num(evaluate(parse(" ".join(expr)))))
        case [verb, *_]:
            return f"unknown command {verb!r}"

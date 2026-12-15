import pytest

from pylabs.lab10_pattern_matching import (BinOp, Call, Neg, Num, Var, evaluate, handle_event, parse,
                                           run_command, simplify, to_text, tokenize)


class TestParser:
    def test_tokenize(self):
        assert list(tokenize("x+2.5")) == [("name", "x"), ("op", "+"), ("num", "2.5")]
        with pytest.raises(SyntaxError):
            list(tokenize("2 $ 3"))

    def test_precedence_and_associativity(self):
        assert parse("1 + 2 * 3") == BinOp("+", Num(1), BinOp("*", Num(2), Num(3)))
        assert parse("8 - 3 - 2") == BinOp("-", BinOp("-", Num(8), Num(3)), Num(2)), "left-assoc"
        assert parse("2 ^ 3 ^ 2") == BinOp("^", Num(2), BinOp("^", Num(3), Num(2))), "right-assoc"
        assert parse("-x ^ 2") == Neg(BinOp("^", Var("x"), Num(2)))

    def test_calls_and_parens(self):
        assert parse("max(1, x)") == Call("max", (Num(1), Var("x")))
        assert parse("(1 + 2) * 3") == BinOp("*", BinOp("+", Num(1), Num(2)), Num(3))

    @pytest.mark.parametrize("bad", ["1 +", "(1", "1 2", ")", "f(1,"])
    def test_syntax_errors(self, bad):
        with pytest.raises(SyntaxError):
            parse(bad)


class TestEvaluate:
    @pytest.mark.parametrize(("text", "env", "expected"), [
        ("1 + 2 * 3", {}, 7),
        ("(1 + 2) * 3", {}, 9),
        ("2 ^ 3 ^ 2", {}, 512),
        ("-2 ^ 2", {}, -4),
        ("x * x + y", {"x": 3, "y": 1}, 10),
        ("sqrt(16) + max(1, 5, 3)", {}, 9),
    ])
    def test_values(self, text, env, expected):
        assert evaluate(parse(text), env) == expected

    def test_errors(self):
        with pytest.raises(NameError, match="undefined"):
            evaluate(parse("x + 1"))
        with pytest.raises(NameError, match="unknown function"):
            evaluate(parse("nope(1)"))
        with pytest.raises(ZeroDivisionError, match="in expression"):
            evaluate(parse("1 / (2 - 2)"))
        with pytest.raises(TypeError):
            evaluate("not a node")


class TestSimplify:
    @pytest.mark.parametrize(("text", "expected"), [
        ("x + 0", "x"),
        ("0 + x * 1", "x"),
        ("x * 0 + y", "y"),
        ("2 * 3 + x", "(6 + x)"),
        ("x ^ 0", "1"),
        ("(x + y) - (x + y)", "0"),
        ("--x", "x"),
        ("x / 0", "(x / 0)"),
    ])
    def test_rules(self, text, expected):
        assert to_text(simplify(parse(text))) == expected

    def test_simplify_preserves_value(self):
        expr = parse("(x + 0) * (1 * y) + 2 ^ 3")
        env = {"x": 2, "y": 5}
        assert evaluate(simplify(expr), env) == evaluate(expr, env) == 18


class TestMatchingData:
    @pytest.mark.parametrize(("event", "expected"), [
        ({"type": "order", "status": "paid", "amount": 5000, "id": 1}, "large payment 5000"),
        ({"type": "order", "status": "paid", "amount": 5, "id": 1}, "order 1 paid"),
        ({"type": "order", "status": "refunded", "id": 2}, "order 2 refunded"),
        ({"type": "user", "user": {"email": "a@b", "name": "A", "age": 3}}, "user a@b (2 extra fields)"),
        ({"type": "user", "user": {"email": "invalid"}}, "ignored user"),
        ({"type": 42}, "invalid"),
        ({"nothing": True}, "invalid"),
    ])
    def test_handle_event(self, event, expected):
        assert handle_event(event) == expected

    @pytest.mark.parametrize(("line", "expected"), [
        ("", "empty"),
        ("quit", "bye"),
        ("go north", "going north"),
        ("go up", "unknown command 'go'"),
        ("drop sword shield", "dropped sword, shield"),
        ("drop", "unknown command 'drop'"),
        ("calc 1 + 2 * 3", "7"),
    ])
    def test_commands(self, line, expected):
        assert run_command(line) == expected

    def test_capture_pattern_pitfall(self):
        RED = "red"
        def colour(c):
            match c:
                case RED:   # noqa: F841 - a bare name CAPTURES, it doesn't compare
                    return "matched anything"
        assert colour("blue") == "matched anything"

        class Colour:
            RED = "red"
        def colour2(c):
            match c:
                case Colour.RED:   # dotted names are value patterns
                    return "red"
                case _:
                    return "other"
        assert colour2("blue") == "other"

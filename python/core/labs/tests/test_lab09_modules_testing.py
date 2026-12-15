import importlib
import logging
import sys
from unittest import mock

import pytest

from pylabs import lab09_modules_testing as lab


# --- import system ----------------------------------------------------------
class TestImports:
    def test_load_object(self):
        assert lab.load_object("os.path:join") is __import__("os").path.join
        assert lab.load_object("collections:OrderedDict.fromkeys")
        with pytest.raises(ValueError):
            lab.load_object("os.path")
        with pytest.raises(ModuleNotFoundError):
            lab.load_object("no_such_module:x")

    def test_modules_are_cached_singletons(self):
        assert importlib.import_module("pylabs.lab09_modules_testing") is lab
        assert sys.modules["pylabs.lab09_modules_testing"] is lab

    def test_discover_plugins_from_a_package_on_disk(self, tmp_path, monkeypatch):
        pkg = tmp_path / "myplugins"
        pkg.mkdir()
        (pkg / "__init__.py").write_text("")
        (pkg / "csv_export.py").write_text("def register(): return 'csv'\n")
        (pkg / "helpers.py").write_text("X = 1\n")
        monkeypatch.syspath_prepend(str(tmp_path))     # undone after the test
        package = importlib.import_module("myplugins")
        plugins = lab.discover_plugins(package)
        assert list(plugins) == ["csv_export"] and plugins["csv_export"].register() == "csv"
        for name in [m for m in sys.modules if m.startswith("myplugins")]:
            monkeypatch.delitem(sys.modules, name)

    def test_module_getattr_deprecation(self):
        with pytest.warns(DeprecationWarning, match="load_object"):
            assert lab.load_plugin is lab.load_object
        with pytest.raises(AttributeError):
            lab.nothing_here

    def test_dunder_all_controls_star_import(self):
        ns = {}
        exec("from pylabs.lab09_modules_testing import *", ns)
        assert "WeatherService" in ns and "slugify" not in ns and "log" not in ns

    def test_reload_re_executes_module_code(self):
        reloaded = importlib.reload(lab)
        assert reloaded is lab, "same module object, re-executed in place"


# --- testing techniques -------------------------------------------------------
@pytest.fixture
def client():
    fake = mock.Mock(spec=["get_json"])          # spec: misspelt methods raise instead of passing silently
    fake.get_json.return_value = {"main": {"temp": 31.5}}
    return fake


@pytest.fixture
def service(client, clock):                       # fixtures compose; `clock` comes from conftest.py
    return lab.WeatherService(client, clock=clock, cache_seconds=600)


class TestWeatherService:
    def test_fetches_and_parses(self, service, client, clock):
        f = service.forecast("  Pune ")
        assert f == lab.Forecast("pune", 31.5, clock.now) and f.is_hot
        client.get_json.assert_called_once_with(lab.WeatherService.BASE, {"q": "pune"})

    def test_caches_until_expiry(self, service, client, clock):
        service.forecast("pune")
        clock.advance(599)
        service.forecast("pune")
        assert client.get_json.call_count == 1
        clock.advance(1)
        service.forecast("pune")
        assert client.get_json.call_count == 2

    @pytest.mark.parametrize("payload", [{}, {"main": {}}, {"main": {"temp": "hot"}}, None],
                             ids=["empty", "no-temp", "not-a-number", "null"])
    def test_bad_payloads_raise_runtime_error_with_cause(self, service, client, payload):
        client.get_json.return_value = payload
        with pytest.raises(RuntimeError, match="bad response") as info:
            service.forecast("pune")
        assert info.value.__cause__ is not None

    def test_serves_stale_on_outage_and_logs(self, service, client, clock, caplog):
        service.forecast("pune")
        clock.advance(3600)
        client.get_json.side_effect = ConnectionError
        with caplog.at_level(logging.WARNING):
            assert service.forecast("pune").temp_c == 31.5
        assert "serving stale" in caplog.text

    def test_outage_without_cache_propagates(self, service, client):
        client.get_json.side_effect = ConnectionError("down")
        with pytest.raises(ConnectionError):
            service.forecast("pune")

    def test_side_effect_sequence(self, service, client, clock):
        client.get_json.side_effect = [{"main": {"temp": 10}}, {"main": {"temp": 20}}]
        assert service.forecast("a").temp_c == 10
        assert service.forecast("b").temp_c == 20

    def test_validation(self, service):
        with pytest.raises(ValueError):
            service.forecast("   ")

    def test_spec_catches_typos(self, client):
        with pytest.raises(AttributeError):
            client.get_jsn

    def test_patch_where_it_is_looked_up(self):
        # patch the name in the module that uses it, not where it was defined
        with mock.patch.object(lab, "datetime") as fake_dt:
            fake_dt.now.return_value = "frozen"
            svc = lab.WeatherService(mock.Mock())
            assert svc._clock() == "frozen"


@pytest.mark.parametrize(("text", "expected"), [
    ("Hello, World!", "hello-world"),
    ("  many   spaces ", "many-spaces"),
    ("Ünïcode", "n-code"),
    ("", ""),
])
def test_slugify(text, expected):
    assert lab.slugify(text) == expected


def test_capsys_and_monkeypatch_env(capsys, monkeypatch):
    monkeypatch.setenv("APP_ENV", "test")
    import os
    print(os.environ["APP_ENV"])
    assert capsys.readouterr().out == "test\n"

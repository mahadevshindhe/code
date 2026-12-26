"""Shared fixtures: pytest discovers conftest.py automatically."""
from pathlib import Path

import altair  # noqa: F401 - slow first imports happen here, not inside an app's run timeout
import pytest
import streamlit as st
from streamlit.testing.v1 import AppTest

APPS = Path(__file__).parent.parent / "apps"


@pytest.fixture(autouse=True)
def fresh_caches():
    """Caches are global to the process, so without this one test's data leaks into the next."""
    st.cache_data.clear()
    st.cache_resource.clear()


@pytest.fixture
def open_app():
    """open_app("lab01_foundations.py") -> an AppTest that hasn't run yet, so state can be seeded."""
    return lambda path: AppTest.from_file(APPS / path, default_timeout=30)

"""Reads the shared fixtures in ``spec/fixtures`` that every language's SDK is tested against."""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any

SPEC = Path(__file__).resolve().parents[2] / "spec"


def read(name: str) -> str:
    return (SPEC / "fixtures" / name).read_text(encoding="utf-8")


def read_json(name: str) -> Any:
    return json.loads(read(name))


def assert_matches(name: str, actual_json: str) -> None:
    """Compare a response with its fixture as JSON, ignoring formatting and property order."""
    assert json.loads(actual_json) == read_json(name), f"{name} differs."

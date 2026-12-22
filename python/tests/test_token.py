"""The shared cases in spec/fixtures/tokens.json: which tokens are accepted, and on what evidence."""

from __future__ import annotations

import json
from typing import Any

import pytest
from cryptography import x509

from veloquix_botrunner._certificate import AUTHORITY
from veloquix_botrunner._token import DEFAULT_AUTHORITY, TokenValidator

from . import fixtures

FIXTURE = fixtures.read_json("tokens.json")


@pytest.mark.parametrize("entry", FIXTURE["cases"], ids=lambda entry: entry["name"])
def test_shared_case(entry: dict[str, Any]) -> None:
    fetches: list[str] = []

    def fetch(url: str) -> str:
        fetches.append(url)
        return json.dumps(FIXTURE["keys"])

    validator = TokenValidator(DEFAULT_AUTHORITY, lambda account, application: True)
    validator._fetch_keys = fetch
    validator._certificate_authority = x509.load_pem_x509_certificate(FIXTURE["authority"].encode())

    caller = validator.validate("Bearer " + entry["token"])

    assert (caller is not None) == entry["accepted"]
    assert bool(fetches) == entry["mayFetchKeys"]


def test_ships_the_authority_in_the_spec() -> None:
    assert (fixtures.SPEC / "ca.crt").read_text(encoding="utf-8") == AUTHORITY

"""Checks that a webhook call really comes from BotRunner and is meant for this bot.

A call is accepted when it carries a signed, unexpired bearer token from the expected issuer whose
account and application ids are accepted.
"""

from __future__ import annotations

import json
import logging
import threading
import time
import urllib.request
from collections.abc import Callable
from dataclasses import dataclass
from datetime import timedelta
from typing import Any

import jwt

DEFAULT_AUTHORITY = "https://auth.veloquix.com/"
_ALTERNATE_AUTHORITY = "https://auth.live.veloquix.com/"
_ACCOUNT_ID_CLAIM = "AccountId"
_APPLICATION_ID_CLAIM = "ApplicationId"
_ALGORITHM = "RS256"
_CLOCK_SKEW = timedelta(minutes=5)
_MINIMUM_KEY_REFRESH_SECONDS = 30.0
_FETCH_TIMEOUT_SECONDS = 10

_log = logging.getLogger("veloquix_botrunner")


@dataclass(frozen=True, slots=True)
class Caller:
    """Who a verified webhook call is for."""

    account_id: str
    application_id: str


class _KeyNotFoundError(Exception):
    """None of the known keys is the one the token says it was signed with."""


def fetch_text(url: str) -> str:
    """Return the body of ``url`` as text."""
    request = urllib.request.Request(url, headers={"Accept": "application/json"})
    with urllib.request.urlopen(request, timeout=_FETCH_TIMEOUT_SECONDS) as response:
        body: bytes = response.read()
    return body.decode("utf-8")


class TokenValidator:
    """Validates the bearer token of a webhook call against the authority's published keys."""

    def __init__(self, authority: str, accepts: Callable[[str, str], bool]) -> None:
        self._accepts = accepts
        self._fetch_keys: Callable[[str], str] = fetch_text

        authority = authority.rstrip("/") + "/"
        self._keys_url = authority + ".well-known/jwks"

        # The default issuer is known by two names; any other authority only trusts itself.
        issuers = (
            [DEFAULT_AUTHORITY, _ALTERNATE_AUTHORITY]
            if authority in (DEFAULT_AUTHORITY, _ALTERNATE_AUTHORITY)
            else [authority]
        )
        self._issuers = {name for issuer in issuers for name in (issuer, issuer.rstrip("/"))}

        self._key_lock = threading.Lock()
        self._keys: list[jwt.PyJWK] | None = None
        self._keys_fetched = 0.0

    def validate(self, authorization: str | None) -> Caller | None:
        """Return who the call is for, or None when it must be refused."""
        token = _read_bearer(authorization)
        if token is None:
            _log.warning("BotRunner webhook refused: no bearer token on the request.")
            return None

        try:
            try:
                claims = self._decode(token, refresh_keys=False)
            except _KeyNotFoundError:
                # The signing key may have been rotated since the keys were fetched.
                claims = self._decode(token, refresh_keys=True)

            account_id = _claim(claims, _ACCOUNT_ID_CLAIM)
            application_id = _claim(claims, _APPLICATION_ID_CLAIM)
            if account_id is None or application_id is None or not self._accepts(account_id, application_id):
                _log.warning(
                    "BotRunner webhook refused: the call is for account '%s', application '%s', "
                    "which this bot does not serve.",
                    account_id,
                    application_id,
                )
                return None

            return Caller(account_id, application_id)
        except (jwt.PyJWTError, _KeyNotFoundError) as error:
            _log.warning("BotRunner webhook refused: %s", str(error) or "the token is not valid")
            return None
        except Exception:
            _log.warning("BotRunner webhook refused: the token could not be checked.", exc_info=True)
            return None

    def _decode(self, token: str, *, refresh_keys: bool) -> dict[str, Any]:
        key_id = jwt.get_unverified_header(token).get("kid")
        keys = self._get_keys(refresh=refresh_keys)
        candidates = [key for key in keys if key.key_id == key_id] if key_id is not None else keys
        if not candidates:
            raise _KeyNotFoundError("the token's signing key is not one of the issuer's keys")

        failure: jwt.PyJWTError | None = None
        for key in candidates:
            try:
                claims: dict[str, Any] = jwt.decode(
                    token,
                    key.key,
                    algorithms=[_ALGORITHM],
                    leeway=_CLOCK_SKEW,
                    options={
                        "require": ["exp"],
                        "verify_aud": False,
                        "verify_iss": False,
                        "verify_iat": False,
                    },
                )
            except jwt.InvalidSignatureError as error:
                failure = error
                continue

            if claims.get("iss") not in self._issuers:
                raise jwt.InvalidIssuerError("the token's issuer is not trusted")
            return claims

        assert failure is not None
        raise failure

    def _get_keys(self, *, refresh: bool) -> list[jwt.PyJWK]:
        cached = self._keys
        stale = refresh and time.monotonic() - self._keys_fetched > _MINIMUM_KEY_REFRESH_SECONDS
        if cached is not None and not stale:
            return cached

        with self._key_lock:
            # Another call may have fetched the keys while this one waited.
            if self._keys is None or self._keys is cached:
                self._keys = _read_keys(self._fetch_keys(self._keys_url))
                self._keys_fetched = time.monotonic()
            return self._keys


def _read_keys(text: str) -> list[jwt.PyJWK]:
    keys: list[jwt.PyJWK] = []
    for entry in json.loads(text).get("keys") or []:
        if not isinstance(entry, dict) or entry.get("kty") != "RSA" or entry.get("use", "sig") != "sig":
            continue
        try:
            keys.append(jwt.PyJWK(entry, algorithm=_ALGORITHM))
        except (jwt.PyJWTError, ValueError):
            continue
    return keys


def _read_bearer(authorization: str | None) -> str | None:
    parts = (authorization or "").split()
    return parts[1] if len(parts) == 2 and parts[0].lower() == "bearer" else None


def _claim(claims: dict[str, Any], name: str) -> str | None:
    value = claims.get(name)
    if isinstance(value, bool) or not isinstance(value, str | int | float):
        return None
    text = str(value)
    return text if text.strip() else None

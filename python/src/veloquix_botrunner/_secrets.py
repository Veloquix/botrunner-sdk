"""Opens secret values BotRunner sealed for one conversation.

AES-256-GCM, laid out as base64 of nonce (12 bytes) + ciphertext + tag (16 bytes), bound to the secret's
name.
"""

from __future__ import annotations

import base64

from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

from .errors import BotRunnerError

_KEY_SIZE = 32
_NONCE_SIZE = 12
_TAG_SIZE = 16


def open_secret(key: str | None, name: str, sealed: str | None) -> str:
    """Return the plain value of the secret ``name``, raising BotRunnerError when it cannot be read."""
    try:
        key_bytes = base64.b64decode(key or "", validate=True)
        sealed_bytes = base64.b64decode(sealed or "", validate=True)
        if len(key_bytes) != _KEY_SIZE or len(sealed_bytes) < _NONCE_SIZE + _TAG_SIZE:
            raise ValueError("The key or the sealed value has the wrong length.")

        nonce, ciphertext_and_tag = sealed_bytes[:_NONCE_SIZE], sealed_bytes[_NONCE_SIZE:]
        return AESGCM(key_bytes).decrypt(nonce, ciphertext_and_tag, name.encode("utf-8")).decode("utf-8")
    except (InvalidTag, ValueError, TypeError) as error:
        raise BotRunnerError(f"The secret '{name}' could not be read.") from error

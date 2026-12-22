"""Checks the certificate a token carries.

It lets a call from any Veloquix site be verified without asking that site for its keys. The
certificate must be issued by Veloquix's certificate authority to the very host that issued the
token: every Veloquix machine has a certificate, only an Auth has that name.
"""

from __future__ import annotations

import base64
import re
from datetime import UTC, datetime
from typing import Any

from cryptography import x509
from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives.asymmetric.rsa import RSAPublicKey

# The same file as spec/ca.crt.
AUTHORITY = """\
-----BEGIN CERTIFICATE-----
MIIEbTCCAtWgAwIBAgIQNyvAAV0SRwYw67zkNTNEmzANBgkqhkiG9w0BAQsFADBA
MR4wHAYDVQQKDBVJTlRFUk5BTC5WRUxPUVVJWC5DT00xHjAcBgNVBAMMFUNlcnRp
ZmljYXRlIEF1dGhvcml0eTAeFw0yNTEyMjkxODUzMjZaFw00NTEyMjkxODUzMjZa
MEAxHjAcBgNVBAoMFUlOVEVSTkFMLlZFTE9RVUlYLkNPTTEeMBwGA1UEAwwVQ2Vy
dGlmaWNhdGUgQXV0aG9yaXR5MIIBojANBgkqhkiG9w0BAQEFAAOCAY8AMIIBigKC
AYEAr27Mgq4xXk2N9eXjCgXTcMEa5in8oXg+OTFBjMzIAPDgMJOXigXuMVnoHl68
ADAXFhHyHk0r/AJ1EvmTMUhrU1Pia9UNLC88GU3hAeBH+R4ge7rNNLs6yAO8pq3N
kutVKScQLfgW5avwSzTj7U2tS9PGbZ23y6fRVuAAJNg+k0/meicT5+DvWHH1yElX
wMSP776XiQU0EOPlN4848AXl1+wGiChRlM9boc8czoP7o6uFc0ewzz7b/o9FQwmg
xSnKSGZprgbnKQW1hmBSadZ6iG20AUbgdMz6kKFq0RASjI/s+j8prvPUgVs+YQ+d
2q4UvPzNO/oUHDmRM37ZmtAvF90sHhgwGF9uZag9yYE0xEfR+RL72BgYUCxOaeTV
J+9+3Q05McO3aJUwfAaf1iWv3fFEG+9S6siOpqUD5hGgCIDOYcE8HHmqTAfBfkT6
ZpuJRR8fUAsrgPXYW0aeh5ZrXEGFi+IJCy9RpLTifP8nmt54f743oXxkcjOz80QO
3IWTAgMBAAGjYzBhMB0GA1UdDgQWBBS1qNriV0Aig2f6rdr4hu9C6WgRWTAfBgNV
HSMEGDAWgBS1qNriV0Aig2f6rdr4hu9C6WgRWTAPBgNVHRMBAf8EBTADAQH/MA4G
A1UdDwEB/wQEAwIBxjANBgkqhkiG9w0BAQsFAAOCAYEAJw3GM31zpKg8usvRjxBj
+Y1fWJReCjGG5gd/AtUUXY+8Kj9RpwawCpjV/6pbDFYOCMfYhHyTLecLcmls5lTH
/zbEYua5pEfIa42p22cvNt0kSQ/PTA9pMiUVRpFZQkI9YpuwJjtJZ9zeoUtLSlvv
++/P+inQdTC9kv4HrJBdiE/2MxEfmZ1IqsIlxRo8D5LjGDbLflnB12BfBvqjdiUj
ymS0FfYJmkHhNtcMbcVipYepiu5awgGmciisydnHZsSoOPSD+XLgeaCzdJBu6CqG
ApmSYN1ux78xVG1kznIHED147/OxFikM0ecJpqNgOE6zj+0yICSYLtkvsZE4GKX2
3xJn6wIbQHF5/tMFs/M6Fczq9Ty42HNpr9yUkBaOxhXxAMpwHuogE+OyK3olwXe+
JSMkpPKZUV9WxuwBCTtt9PeENvv7Y9RQoaiDoKanb+ufVbfUA0bMMUViZf3NkS1S
Ml4198AWdIXwFtuQu8fCW45REeXdTYxrWVCBo1Vep30I
-----END CERTIFICATE-----
"""

_SITE_ISSUER = re.compile(r"https://(auth\.live(?:\.[a-z0-9-]+)?\.veloquix\.com)/?")


def certificate_key(carried: Any, issuer: Any, authority: x509.Certificate) -> RSAPublicKey | None:
    """Return the key of the token's certificate, or None when it carries none that can be trusted."""
    site = _SITE_ISSUER.fullmatch(issuer) if isinstance(issuer, str) else None
    if site is None or not isinstance(carried, list) or not carried:
        return None

    try:
        certificate = x509.load_der_x509_certificate(base64.b64decode(carried[0], validate=True))
        certificate.verify_directly_issued_by(authority)
        names = certificate.extensions.get_extension_for_class(x509.SubjectAlternativeName).value
        key = certificate.public_key()
    except (ValueError, TypeError, InvalidSignature, x509.ExtensionNotFound):
        return None

    now = datetime.now(UTC)
    if not certificate.not_valid_before_utc <= now <= certificate.not_valid_after_utc:
        return None
    if site[1] not in names.get_values_for_type(x509.DNSName):
        return None
    return key if isinstance(key, RSAPublicKey) and key.key_size >= 2048 else None

"""Writes fixtures/tokens.json: tokens every SDK must accept or refuse, signed under a throwaway CA.

Needs `cryptography` and `PyJWT`. Every run makes new keys and keeps none of them.
"""

import base64
import json
from datetime import UTC, datetime, timedelta
from pathlib import Path

import jwt
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.x509.oid import NameOID

MAIN = "auth.live.veloquix.com"
PORT_CHARLES = "auth.live.portcharles.veloquix.com"
LATER = "auth.live.another-site.veloquix.com"
START = datetime(2026, 1, 1, tzinfo=UTC)
END = datetime(2125, 1, 1, tzinfo=UTC)


def new_key():
    return rsa.generate_private_key(public_exponent=65537, key_size=2048)


def name(text):
    return x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, text)])


class Authority:
    # Every CA here has the same name, so a name alone never passes for the right key.
    def __init__(self):
        self.key = new_key()
        self.certificate = (
            x509.CertificateBuilder()
            .subject_name(name("Certificate Authority")).issuer_name(name("Certificate Authority"))
            .public_key(self.key.public_key()).serial_number(x509.random_serial_number())
            .not_valid_before(START).not_valid_after(END)
            .add_extension(x509.BasicConstraints(ca=True, path_length=None), critical=True)
            .add_extension(usage(ca=True), critical=True)
            .sign(self.key, hashes.SHA256())
        )

    def pem(self):
        return self.certificate.public_bytes(serialization.Encoding.PEM).decode()

    def issue(self, key, common_name, dns=None, until=END):
        builder = (
            x509.CertificateBuilder()
            .subject_name(name(common_name)).issuer_name(self.certificate.subject)
            .public_key(key.public_key()).serial_number(x509.random_serial_number())
            .not_valid_before(START).not_valid_after(until)
            .add_extension(usage(ca=False), critical=True)
        )
        if dns:
            builder = builder.add_extension(x509.SubjectAlternativeName([x509.DNSName(dns)]), critical=False)
        certificate = builder.sign(self.key, hashes.SHA256())
        return base64.b64encode(certificate.public_bytes(serialization.Encoding.DER)).decode()


def usage(ca):
    return x509.KeyUsage(
        digital_signature=True, content_commitment=False, key_encipherment=not ca, data_encipherment=False,
        key_agreement=False, key_cert_sign=ca, crl_sign=ca, encipher_only=False, decipher_only=False)


def token(key, issuer, certificate=None, key_id="carried"):
    claims = {
        "iss": f"https://{issuer}/", "AccountId": "1001", "ApplicationId": "app-1",
        "nbf": int(START.timestamp()), "exp": int((END - timedelta(days=1)).timestamp()),
    }
    headers = {"kid": key_id} | ({"x5c": [certificate]} if certificate else {})
    return jwt.encode(claims, key, algorithm="RS256", headers=headers)


ours, stranger = Authority(), Authority()
published, key = new_key(), new_key()
expired = datetime(2026, 2, 1, tzinfo=UTC)

# (what it shows, accepted, whether checking it may ask for the published keys, token)
cases = [
    ("a certificate in the main site's name", True, False, token(key, MAIN, ours.issue(key, MAIN, MAIN))),
    ("a certificate in Port Charles's name", True, False,
     token(key, PORT_CHARLES, ours.issue(key, PORT_CHARLES, PORT_CHARLES))),
    ("a certificate in the name of a site added later", True, False, token(key, LATER, ours.issue(key, LATER, LATER))),
    ("no certificate, signed with a published key", True, True, token(published, MAIN, key_id="published")),
    ("a published key whose certificate is in another name", True, True,
     token(published, MAIN, ours.issue(published, "secrets-one.live.veloquix.com", "secrets-one.live.veloquix.com"), "published")),
    ("another machine's certificate on a main site token", False, True,
     token(key, MAIN, ours.issue(key, "accounts-one.live.veloquix.com", "accounts-one.live.veloquix.com"))),
    ("another machine's certificate on a Port Charles token", False, False,
     token(key, PORT_CHARLES, ours.issue(key, "wsb.live.portcharles.veloquix.com", "wsb.live.portcharles.veloquix.com"))),
    ("another machine naming itself as the issuer", False, False,
     token(key, "wsb.live.portcharles.veloquix.com",
           ours.issue(key, "wsb.live.portcharles.veloquix.com", "wsb.live.portcharles.veloquix.com"))),
    ("another environment's Auth", False, False,
     token(key, "auth.dev.veloquix.com", ours.issue(key, "auth.dev.veloquix.com", "auth.dev.veloquix.com"))),
    ("the right name from an unknown CA", False, False,
     token(key, PORT_CHARLES, stranger.issue(key, PORT_CHARLES, PORT_CHARLES))),
    ("the main site's name from an unknown CA", False, True, token(key, MAIN, stranger.issue(key, MAIN, MAIN))),
    ("the main site's certificate on a Port Charles token", False, False,
     token(key, PORT_CHARLES, ours.issue(key, MAIN, MAIN))),
    ("an expired certificate", False, False,
     token(key, PORT_CHARLES, ours.issue(key, PORT_CHARLES, PORT_CHARLES, until=expired))),
    ("the name only in the subject", False, False, token(key, PORT_CHARLES, ours.issue(key, PORT_CHARLES))),
    ("a wildcard certificate", False, False,
     token(key, PORT_CHARLES, ours.issue(key, PORT_CHARLES, "*.live.portcharles.veloquix.com"))),
    ("a good certificate that did not sign the token", False, False,
     token(new_key(), PORT_CHARLES, ours.issue(key, PORT_CHARLES, PORT_CHARLES))),
    ("an unreadable certificate", False, False, token(key, PORT_CHARLES, "bm90IGEgY2VydGlmaWNhdGU=")),
    ("a Port Charles token signed with a published key", False, False, token(published, PORT_CHARLES, key_id="published")),
]

jwk = jwt.algorithms.RSAAlgorithm.to_jwk(published.public_key(), as_dict=True)
fixture = {
    "authority": ours.pem(),
    "keys": {"keys": [{**jwk, "kid": "published", "use": "sig", "alg": "RS256"}]},
    "cases": [{"name": n, "accepted": a, "mayFetchKeys": f, "token": t} for n, a, f, t in cases],
}
path = Path(__file__).parent / "fixtures" / "tokens.json"
path.write_text(json.dumps(fixture, indent=2) + "\n", encoding="utf-8")

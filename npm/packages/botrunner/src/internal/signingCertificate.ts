import { Buffer } from "node:buffer";
import { X509Certificate, type KeyObject } from "node:crypto";

/** Veloquix's certificate authority; the same file as `spec/ca.crt`. */
export const veloquixAuthority = `-----BEGIN CERTIFICATE-----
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
`;

const siteIssuer = /^https:\/\/(auth\.live(?:\.[a-z0-9-]+)?\.veloquix\.com)\/?$/;

/**
 * Returns the key of the certificate a token carries, or `undefined` when it carries none that can be
 * trusted. It lets a call from any Veloquix site be verified without asking that site for its keys. The
 * certificate must be issued by Veloquix's certificate authority to the very host that issued the token:
 * every Veloquix machine has a certificate, only an Auth has that name.
 */
export function certificateKey(carried: unknown, issuer: unknown, authority: X509Certificate): KeyObject | undefined {
  const host = typeof issuer === "string" ? siteIssuer.exec(issuer)?.[1] : undefined;
  const encoded: unknown = Array.isArray(carried) ? carried[0] : undefined;
  if (host === undefined || typeof encoded !== "string") {
    return undefined;
  }

  let certificate: X509Certificate;
  try {
    certificate = new X509Certificate(Buffer.from(encoded, "base64"));
  } catch {
    return undefined;
  }

  const now = Date.now();
  const trusted =
    certificate.checkIssued(authority) &&
    certificate.verify(authority.publicKey) &&
    certificate.checkHost(host, { subject: "never", wildcards: false }) !== undefined &&
    Date.parse(certificate.validFrom) <= now &&
    now <= Date.parse(certificate.validTo);
  return trusted ? certificate.publicKey : undefined;
}

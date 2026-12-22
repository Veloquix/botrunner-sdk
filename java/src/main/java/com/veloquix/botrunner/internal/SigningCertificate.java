package com.veloquix.botrunner.internal;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks the certificate a token carries, so that a call from any Veloquix site can be verified without
 * asking that site for its keys. The certificate must be issued by Veloquix's certificate authority to the
 * very host that issued the token: every Veloquix machine has a certificate, only an Auth has that name.
 */
public final class SigningCertificate {
    /** Veloquix's certificate authority; the same file as {@code spec/ca.crt}. */
    public static final String AUTHORITY = """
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
            """;

    private static final Pattern SITE_ISSUER =
            Pattern.compile("https://(auth\\.live(?:\\.[a-z0-9-]+)?\\.veloquix\\.com)/?");
    private static final int DNS_NAME = 2;
    private static final int MINIMUM_KEY_BITS = 2048;

    private SigningCertificate() {
    }

    /** Returns the key of the token's certificate, or null when it carries none that can be trusted. */
    static RSAPublicKey trustedKey(JsonNode carried, String issuer, X509Certificate authority) {
        Matcher site = SITE_ISSUER.matcher(issuer == null ? "" : issuer);
        if (!site.matches() || !carried.path(0).isTextual()) {
            return null;
        }

        try {
            X509Certificate certificate = read(Base64.getDecoder().decode(carried.path(0).textValue()));
            certificate.verify(authority.getPublicKey());
            certificate.checkValidity();
            boolean named = certificate.getIssuerX500Principal().equals(authority.getSubjectX500Principal())
                    && hasName(certificate, site.group(1));
            return named && certificate.getPublicKey() instanceof RSAPublicKey key
                    && key.getModulus().bitLength() >= MINIMUM_KEY_BITS ? key : null;
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            return null;
        }
    }

    static X509Certificate read(String pem) {
        try {
            return read(pem.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException ex) {
            throw new IllegalArgumentException("The certificate authority is unreadable.", ex);
        }
    }

    private static X509Certificate read(byte[] encoded) throws GeneralSecurityException {
        return (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(encoded));
    }

    private static boolean hasName(X509Certificate certificate, String host) throws GeneralSecurityException {
        Collection<List<?>> names = certificate.getSubjectAlternativeNames();
        return names != null && names.stream()
                .anyMatch(name -> name.get(0).equals(DNS_NAME) && host.equals(name.get(1)));
    }
}

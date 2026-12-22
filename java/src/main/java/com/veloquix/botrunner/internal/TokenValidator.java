package com.veloquix.botrunner.internal;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * Checks that a webhook call really comes from BotRunner and is meant for this bot: a signed, unexpired
 * bearer token from the expected issuer whose account and application ids are accepted.
 */
public final class TokenValidator {
    private static final String DEFAULT_AUTHORITY = "https://auth.veloquix.com/";
    private static final String ALTERNATE_AUTHORITY = "https://auth.live.veloquix.com/";
    private static final String ACCOUNT_ID_CLAIM = "AccountId";
    private static final String APPLICATION_ID_CLAIM = "ApplicationId";
    private static final String ALGORITHM = "RS256";
    private static final int MINIMUM_KEY_BITS = 2048;
    private static final long CLOCK_SKEW_SECONDS = Duration.ofMinutes(5).toSeconds();
    private static final Duration MINIMUM_KEY_REFRESH_INTERVAL = Duration.ofSeconds(30);
    private static final Duration FETCH_TIMEOUT = Duration.ofSeconds(10);
    private static final String KEY_NOT_FOUND = "the token was signed with a key that is not published";
    private static final String REFUSED = "BotRunner webhook refused: ";

    private static final Logger LOG = System.getLogger("com.veloquix.botrunner");

    private final BiPredicate<String, String> accepts;
    private final KeyFetcher fetchKeys;
    private final URI keysUrl;
    private final Set<String> issuers = new LinkedHashSet<>();
    private final X509Certificate certificateAuthority;
    private final Object keyLock = new Object();
    private volatile KeySet keys;

    /**
     * Takes the authority that issues the tokens, the test deciding which account and application ids
     * are accepted, and optionally a replacement for the HTTP download of the signing keys.
     */
    public TokenValidator(String authority, BiPredicate<String, String> accepts, KeyFetcher fetchKeys) {
        this(authority, accepts, fetchKeys, SigningCertificate.AUTHORITY);
    }

    /** As above, with the authority (PEM) that vouches for the certificates Veloquix's tokens carry. */
    public TokenValidator(String authority, BiPredicate<String, String> accepts, KeyFetcher fetchKeys,
            String certificateAuthority) {
        this.accepts = accepts;
        this.fetchKeys = fetchKeys != null ? fetchKeys : TokenValidator::download;

        String normalized = trimSlashes(authority) + "/";
        this.keysUrl = URI.create(normalized + ".well-known/jwks");

        // The default issuer is known by two names; any other authority only trusts itself.
        boolean isVeloquix = normalized.equals(DEFAULT_AUTHORITY) || normalized.equals(ALTERNATE_AUTHORITY);
        this.certificateAuthority = isVeloquix ? SigningCertificate.read(certificateAuthority) : null;
        List<String> names = isVeloquix ? List.of(DEFAULT_AUTHORITY, ALTERNATE_AUTHORITY) : List.of(normalized);
        for (String name : names) {
            issuers.add(name);
            issuers.add(trimSlashes(name));
        }
    }

    /** Returns who the call is for, or null when it must be refused. */
    public Caller validate(String authorizationHeader) {
        String token = readBearer(authorizationHeader);
        if (token == null) {
            LOG.log(Level.WARNING, REFUSED + "no bearer token on the request.");
            return null;
        }

        try {
            Jwt jwt = Jwt.parse(token);
            String problem = jwt.problem != null ? jwt.problem : check(jwt, false);
            if (KEY_NOT_FOUND.equals(problem)) {
                // The signing key may have been rotated since the keys were fetched.
                problem = check(jwt, true);
            }

            if (problem != null) {
                LOG.log(Level.WARNING, REFUSED + problem + ".");
                return null;
            }

            String accountId = claim(jwt.claims, ACCOUNT_ID_CLAIM);
            String applicationId = claim(jwt.claims, APPLICATION_ID_CLAIM);
            if (accountId == null || applicationId == null || !accepts.test(accountId, applicationId)) {
                LOG.log(Level.WARNING, REFUSED + "the call is for account '" + accountId + "', application '"
                        + applicationId + "', which this bot does not serve.");
                return null;
            }

            return new Caller(accountId, applicationId);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            LOG.log(Level.WARNING, REFUSED + "the token could not be checked.", ex);
            return null;
        } catch (Exception ex) {
            LOG.log(Level.WARNING, REFUSED + "the token could not be checked.", ex);
            return null;
        }
    }

    /**
     * Finds the key the issuer's word rests on, verifies the signature and only then looks at the rest of
     * what the token claims. Returns what is wrong, or null.
     */
    private String check(Jwt jwt, boolean refreshKeys) throws Exception {
        JsonNode claims = Json.VARIABLES.readTree(jwt.payload);
        if (claims == null || !claims.isObject()) {
            return "the token has no claims";
        }

        String issuer = claims.path("iss").textValue();
        RSAPublicKey carried = certificateAuthority == null
                ? null
                : SigningCertificate.trustedKey(jwt.certificates, issuer, certificateAuthority);
        List<SigningKey> candidates;
        if (carried != null) {
            candidates = List.of(new SigningKey(jwt.keyId, carried));
        } else if (!issuers.contains(issuer)) {
            // The published keys only speak for the authority they came from.
            return "the token comes from an issuer this bot does not trust";
        } else {
            candidates = candidates(jwt.keyId, keys(refreshKeys));
        }

        if (candidates.isEmpty()) {
            return KEY_NOT_FOUND;
        }

        boolean signed = false;
        for (SigningKey candidate : candidates) {
            signed = signed || verify(candidate.key(), jwt.signedBytes, jwt.signature);
        }

        if (!signed) {
            return "the token's signature is not valid";
        }

        JsonNode expires = claims.get("exp");
        JsonNode notBefore = claims.get("nbf");
        if (expires == null || !expires.isNumber()) {
            return "the token has no expiry";
        }

        if (notBefore != null && !notBefore.isNumber()) {
            return "the token's start time is not readable";
        }

        double now = Instant.now().getEpochSecond();
        if (now > expires.doubleValue() + CLOCK_SKEW_SECONDS) {
            return "the token has expired";
        }

        if (notBefore != null) {
            if (notBefore.doubleValue() > expires.doubleValue()) {
                return "the token's lifetime is not valid";
            }

            if (now + CLOCK_SKEW_SECONDS < notBefore.doubleValue()) {
                return "the token is not valid yet";
            }
        }

        jwt.claims = claims;
        return null;
    }

    private static List<SigningKey> candidates(String keyId, List<SigningKey> keys) {
        if (keyId == null) {
            return keys.size() == 1 ? keys : List.of();
        }

        return keys.stream().filter(key -> keyId.equals(key.id())).toList();
    }

    private static boolean verify(RSAPublicKey key, byte[] signedBytes, byte[] signature) {
        try {
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(key);
            verifier.update(signedBytes);
            return verifier.verify(signature);
        } catch (GeneralSecurityException ex) {
            return false;
        }
    }

    private List<SigningKey> keys(boolean refresh) throws Exception {
        KeySet cached = keys;
        boolean refreshDue = refresh && cached != null
                && Duration.between(cached.fetched(), Instant.now()).compareTo(MINIMUM_KEY_REFRESH_INTERVAL) > 0;
        if (cached != null && !refreshDue) {
            return cached.keys();
        }

        synchronized (keyLock) {
            // Another call may have fetched the keys while this one waited.
            if (keys == null || keys == cached) {
                keys = new KeySet(readKeys(fetchKeys.fetch(keysUrl)), Instant.now());
            }

            return keys.keys();
        }
    }

    private static List<SigningKey> readKeys(String json) throws IOException {
        List<SigningKey> keys = new ArrayList<>();
        JsonNode list = Json.VARIABLES.readTree(json == null ? "" : json).path("keys");
        for (JsonNode entry : list) {
            String use = entry.path("use").asText("");
            if (!"RSA".equals(entry.path("kty").asText()) || !(use.isEmpty() || use.equals("sig"))) {
                continue;
            }

            try {
                BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(entry.path("n").asText()));
                BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(entry.path("e").asText()));
                if (modulus.bitLength() < MINIMUM_KEY_BITS) {
                    continue;
                }

                RSAPublicKey key = (RSAPublicKey) KeyFactory.getInstance("RSA")
                        .generatePublic(new RSAPublicKeySpec(modulus, exponent));
                keys.add(new SigningKey(entry.path("kid").isTextual() ? entry.path("kid").textValue() : null, key));
            } catch (GeneralSecurityException | IllegalArgumentException ex) {
                // A key that cannot be read is left out; a token signed with it finds no key.
            }
        }

        return List.copyOf(keys);
    }

    private static String download(URI url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(url).timeout(FETCH_TIMEOUT).GET().build();
        HttpResponse<String> response = Http.CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() < 200 || response.statusCode() > 299) {
            throw new IOException("The signing keys could not be fetched: " + response.statusCode() + ".");
        }

        return response.body();
    }

    private static String readBearer(String authorizationHeader) {
        String[] parts = (authorizationHeader == null ? "" : authorizationHeader).trim().split(" +");
        return parts.length == 2 && parts[0].equalsIgnoreCase("Bearer") ? parts[1] : null;
    }

    private static String claim(JsonNode claims, String name) {
        JsonNode value = claims == null ? null : claims.get(name);
        if (value == null || !(value.isTextual() || value.isNumber())) {
            return null;
        }

        String text = value.asText();
        return text.isBlank() ? null : text;
    }

    private static String trimSlashes(String text) {
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == '/') {
            end--;
        }

        return text.substring(0, end);
    }

    private record SigningKey(String id, RSAPublicKey key) {
    }

    private record KeySet(List<SigningKey> keys, Instant fetched) {
    }

    /** Created on first use so that a bot with its own key source never starts an HTTP client. */
    private static final class Http {
        static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(FETCH_TIMEOUT).build();
    }

    /** The three parts of a compact JWT. Nothing in the payload is trusted until the signature is verified. */
    private static final class Jwt {
        String problem;
        String keyId;
        JsonNode certificates;
        byte[] signedBytes;
        byte[] payload;
        byte[] signature;
        JsonNode claims;

        static Jwt parse(String token) {
            Jwt jwt = new Jwt();
            String[] parts = token.split("\\.", -1);
            if (parts.length != 3 || parts[0].isEmpty() || parts[1].isEmpty() || parts[2].isEmpty()) {
                jwt.problem = "the token is not a signed JWT";
                return jwt;
            }

            JsonNode header;
            try {
                Base64.Decoder decoder = Base64.getUrlDecoder();
                header = Json.VARIABLES.readTree(decoder.decode(parts[0]));
                jwt.payload = decoder.decode(parts[1]);
                jwt.signature = decoder.decode(parts[2]);
            } catch (IOException | IllegalArgumentException ex) {
                jwt.problem = "the token is not a signed JWT";
                return jwt;
            }

            if (header == null || !header.isObject()) {
                jwt.problem = "the token is not a signed JWT";
            } else if (!header.path("alg").isTextual() || !ALGORITHM.equals(header.path("alg").textValue())) {
                // Only RS256 is accepted: never an unsigned token and never a shared-secret signature.
                jwt.problem = "the token is not signed with " + ALGORITHM;
            } else if (header.has("crit")) {
                jwt.problem = "the token requires an extension this SDK does not support";
            } else {
                jwt.keyId = header.path("kid").isTextual() ? header.path("kid").textValue() : null;
                jwt.certificates = header.path("x5c");
                jwt.signedBytes = (parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII);
            }

            return jwt;
        }
    }
}

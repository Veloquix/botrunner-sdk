using System;
using System.Security.Cryptography.X509Certificates;
using System.Text.RegularExpressions;
using Microsoft.IdentityModel.JsonWebTokens;
using Microsoft.IdentityModel.Tokens;

namespace Veloquix.BotRunner.Internal;

/// <summary>
/// Checks the certificate a token carries, so that a call from any Veloquix site can be verified without
/// asking that site for its keys. The certificate must be issued by Veloquix's certificate authority to
/// the very host that issued the token: every Veloquix machine has a certificate, only an Auth has that name.
/// </summary>
internal static partial class SigningCertificate
{
    /// <summary>Veloquix's certificate authority; the same file as <c>spec/ca.crt</c>.</summary>
    internal const string Authority = """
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

    /// <summary>The key of the token's certificate, or null when it carries none that can be trusted.</summary>
    public static SecurityKey TrustedKey(JsonWebToken token, X509Certificate2 authority)
    {
        if (IssuerHost(token.Issuer) is not { } host ||
            !token.TryGetHeaderValue<string[]>(JwtHeaderParameterNames.X5c, out var carried) || carried is not [var encoded, ..])
        {
            return null;
        }

        X509Certificate2 certificate;
        try
        {
            certificate = X509CertificateLoader.LoadCertificate(Convert.FromBase64String(encoded));
        }
        catch (Exception ex) when (ex is FormatException or System.Security.Cryptography.CryptographicException)
        {
            return null;
        }

        using var chain = new X509Chain();
        chain.ChainPolicy.TrustMode = X509ChainTrustMode.CustomRootTrust;
        chain.ChainPolicy.CustomTrustStore.Add(authority);
        chain.ChainPolicy.RevocationMode = X509RevocationMode.NoCheck;
        chain.ChainPolicy.DisableCertificateDownloads = true;

        return certificate.MatchesHostname(host, allowWildcards: false, allowCommonName: false) && chain.Build(certificate)
            ? new X509SecurityKey(certificate)
            : null;
    }

    /// <summary>The host of a Veloquix site's Auth, or null when the issuer is anything else.</summary>
    public static string IssuerHost(string issuer)
        => SiteIssuer().Match(issuer ?? string.Empty) is { Success: true } match ? match.Groups["host"].Value : null;

    [GeneratedRegex(@"^https://(?<host>auth\.live(\.[a-z0-9-]+)?\.veloquix\.com)/?\z", RegexOptions.CultureInvariant)]
    private static partial Regex SiteIssuer();
}

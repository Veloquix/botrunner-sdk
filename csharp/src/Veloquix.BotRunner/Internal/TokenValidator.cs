using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using System.Net.Http;
using System.Security.Cryptography.X509Certificates;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.Extensions.Logging;
using Microsoft.IdentityModel.JsonWebTokens;
using Microsoft.IdentityModel.Tokens;

namespace Veloquix.BotRunner.Internal;

/// <summary>Who a verified webhook call is for.</summary>
internal sealed record Caller(string AccountId, string ApplicationId);

/// <summary>
/// Checks that a webhook call really comes from BotRunner and is meant for this bot: a signed, unexpired
/// bearer token from the expected issuer whose account and application ids are accepted.
/// </summary>
internal sealed class TokenValidator
{
    private const string DefaultAuthority = "https://auth.veloquix.com/";
    private const string AlternateAuthority = "https://auth.live.veloquix.com/";
    private const string AccountIdClaim = "AccountId";
    private const string ApplicationIdClaim = "ApplicationId";
    private static readonly TimeSpan MinimumKeyRefreshInterval = TimeSpan.FromSeconds(30);

    private static readonly HttpClient Http = new() { Timeout = TimeSpan.FromSeconds(10) };
    private static readonly JsonWebTokenHandler Handler = new();

    private readonly BotRunnerOptions _options;
    private readonly ILogger _logger;
    private readonly Func<Uri, CancellationToken, Task<string>> _fetchKeys;
    private readonly Uri _keysUrl;
    private readonly string[] _issuers;
    private readonly X509Certificate2 _certificateAuthority;
    private readonly SemaphoreSlim _keyLock = new(1, 1);
    private JsonWebKeySet _keys;
    private DateTimeOffset _keysFetched = DateTimeOffset.MinValue;

    public TokenValidator(BotRunnerOptions options, ILogger logger, Func<Uri, CancellationToken, Task<string>> fetchKeys = null,
        string certificateAuthority = SigningCertificate.Authority)
    {
        _options = options;
        _logger = logger;
        _fetchKeys = fetchKeys ?? ((url, cancellationToken) => Http.GetStringAsync(url, cancellationToken));

        var authority = options.Authority.TrimEnd('/') + "/";
        _keysUrl = new Uri(new Uri(authority), ".well-known/jwks");

        // The default issuer is known by two names; any other authority only trusts itself.
        var isVeloquix = authority is DefaultAuthority or AlternateAuthority;
        string[] issuers = isVeloquix ? [DefaultAuthority, AlternateAuthority] : [authority];
        _issuers = issuers.SelectMany(issuer => new[] { issuer, issuer.TrimEnd('/') }).ToArray();
        _certificateAuthority = isVeloquix ? X509Certificate2.CreateFromPem(certificateAuthority) : null;
    }

    /// <summary>Returns who the call is for, or null when it must be refused.</summary>
    public async Task<Caller> ValidateAsync(string authorizationHeader, CancellationToken cancellationToken)
    {
        var token = ReadBearer(authorizationHeader);
        if (token == null)
        {
            _logger.LogWarning("BotRunner webhook refused: no bearer token on the request.");
            return null;
        }

        try
        {
            var jwt = Handler.ReadJsonWebToken(token);
            var carried = _certificateAuthority == null ? null : SigningCertificate.TrustedKey(jwt, _certificateAuthority);
            var result = carried != null
                ? await ValidateAsync(token, [jwt.Issuer], [carried])
                : await ValidateAsync(token, _issuers, await KeysFor(jwt, refresh: false, cancellationToken));
            if (carried == null && !result.IsValid && result.Exception is SecurityTokenSignatureKeyNotFoundException)
            {
                // The signing key may have been rotated since the keys were fetched.
                result = await ValidateAsync(token, _issuers, await KeysFor(jwt, refresh: true, cancellationToken));
            }

            if (!result.IsValid)
            {
                _logger.LogWarning("BotRunner webhook refused: {Reason}", result.Exception?.Message ?? "the token is not valid");
                return null;
            }

            var accountId = Claim(result.Claims, AccountIdClaim);
            var applicationId = Claim(result.Claims, ApplicationIdClaim);
            if (accountId == null || applicationId == null || !_options.Accepts(accountId, applicationId))
            {
                _logger.LogWarning(
                    "BotRunner webhook refused: the call is for account '{AccountId}', application '{ApplicationId}', which this bot does not serve.",
                    accountId, applicationId);
                return null;
            }

            return new Caller(accountId, applicationId);
        }
        catch (Exception ex) when (ex is not OperationCanceledException)
        {
            _logger.LogWarning(ex, "BotRunner webhook refused: the token could not be checked.");
            return null;
        }
    }

    private static async Task<TokenValidationResult> ValidateAsync(string token, string[] issuers, IEnumerable<SecurityKey> keys)
        => await Handler.ValidateTokenAsync(token, new TokenValidationParameters
        {
            ValidateIssuer = true,
            ValidIssuers = issuers,
            ValidateAudience = false,
            ValidateIssuerSigningKey = true,
            IssuerSigningKeys = keys,
            ValidateLifetime = true
        });

    // The published keys only speak for the authority they came from, so nobody else's token needs them.
    private async Task<IEnumerable<SecurityKey>> KeysFor(JsonWebToken token, bool refresh, CancellationToken cancellationToken)
        => _issuers.Contains(token.Issuer)
            ? await GetKeysAsync(refresh, cancellationToken)
            : throw new SecurityTokenInvalidIssuerException($"The token comes from '{token.Issuer}', without a certificate that proves it.");

    private async Task<IEnumerable<SecurityKey>> GetKeysAsync(bool refresh, CancellationToken cancellationToken)
    {
        var cached = _keys;
        if (cached != null && !(refresh && DateTimeOffset.UtcNow - _keysFetched > MinimumKeyRefreshInterval))
        {
            return cached.GetSigningKeys();
        }

        await _keyLock.WaitAsync(cancellationToken);
        try
        {
            if (_keys == null || ReferenceEquals(_keys, cached))
            {
                var json = await _fetchKeys(_keysUrl, cancellationToken);
                _keys = new JsonWebKeySet(json);
                _keysFetched = DateTimeOffset.UtcNow;
            }

            return _keys.GetSigningKeys();
        }
        finally
        {
            _keyLock.Release();
        }
    }

    private static string ReadBearer(string authorizationHeader)
    {
        var parts = (authorizationHeader ?? string.Empty).Split(' ', StringSplitOptions.RemoveEmptyEntries);
        return parts.Length == 2 && string.Equals(parts[0], "Bearer", StringComparison.OrdinalIgnoreCase) ? parts[1] : null;
    }

    private static string Claim(IDictionary<string, object> claims, string name)
    {
        if (claims == null || !claims.TryGetValue(name, out var value) || value == null)
        {
            return null;
        }

        var text = Convert.ToString(value, CultureInfo.InvariantCulture);
        return string.IsNullOrWhiteSpace(text) ? null : text;
    }
}

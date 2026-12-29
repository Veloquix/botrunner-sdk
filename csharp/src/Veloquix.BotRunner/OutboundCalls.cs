using System;
using System.Collections.Generic;
using System.Net.Http;
using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using System.Threading;
using System.Threading.Tasks;

namespace Veloquix.BotRunner;

/// <summary>How <see cref="OutboundCalls"/> reaches Veloquix, and as which application.</summary>
public sealed class OutboundCallsOptions
{
    /// <summary>Where calls are started unless <see cref="Endpoint"/> says otherwise.</summary>
    public const string DefaultEndpoint = "https://omni-ingress.live.veloquix.com";

    /// <summary>Where application tokens come from unless <see cref="Authority"/> says otherwise.</summary>
    public const string DefaultAuthority = "https://auth.veloquix.com";

    /// <summary>Your Veloquix account id.</summary>
    public string AccountId { get; set; }

    /// <summary>Your bot's application id.</summary>
    public string ApplicationId { get; set; }

    /// <summary>Your application's client id, from the portal.</summary>
    public string ClientId { get; set; }

    /// <summary>Your application's client secret. Keep it in your server's secret store.</summary>
    public string ClientSecret { get; set; }

    /// <summary>Instead of <see cref="ClientId"/> and <see cref="ClientSecret"/>: your own way of getting an application token.</summary>
    public Func<CancellationToken, Task<string>> TokenProvider { get; set; }

    /// <summary>Where calls are started. Leave this alone unless Veloquix tells you otherwise.</summary>
    public string Endpoint { get; set; } = DefaultEndpoint;

    /// <summary>Where application tokens come from. Leave this alone unless Veloquix tells you otherwise.</summary>
    public string Authority { get; set; } = DefaultAuthority;
}

/// <summary>A call for the bot to place.</summary>
public sealed class OutboundCall
{
    /// <summary>The number to call, in E.164 form.</summary>
    public string To { get; set; }

    /// <summary>The caller ID: one of the bot's own voice numbers, in E.164 form.</summary>
    public string From { get; set; }

    /// <summary>How long to let it ring, 1 to 120 seconds. Keep it short enough to stay out of voicemail.</summary>
    public int TimeoutSeconds { get; set; } = 30;

    /// <summary>Whether to work out, once the call is answered, if a person or a machine picked up.</summary>
    public bool DetectAnsweringMachine { get; set; } = true;

    /// <summary>The action name your handler sees for this dial. Optional.</summary>
    public string ActionName { get; set; }
}

/// <summary>
/// A dial that is under way. Nothing has been answered yet: your handler hears <c>OutboundCallStarted</c> or
/// <c>ConnectionMissed</c> next, under this conversation.
/// </summary>
public sealed class StartedCall
{
    internal StartedCall(string conversationId, string connectionId)
    {
        ConversationId = conversationId;
        ConnectionId = connectionId;
    }

    public string ConversationId { get; }

    /// <summary>The connection the phone call belongs to once it is answered.</summary>
    public string ConnectionId { get; }
}

/// <summary>Veloquix did not start the call, or could not be reached. The message says which and why.</summary>
public class OutboundCallException : BotRunnerException
{
    public OutboundCallException(string message, int? status = null, Exception innerException = null)
        : base(message, innerException)
    {
        Status = status;
    }

    /// <summary>The HTTP status Veloquix answered with, when it answered.</summary>
    public int? Status { get; }
}

/// <summary>
/// Starts a phone call from your own code when no conversation is open: a reminder at nine, an alert when a job
/// fails. (Inside a conversation, return an <c>OutboundDial</c> action instead.) The bot calls
/// <see cref="OutboundCall.To"/> from one of its own numbers, and everything that follows reaches your handler like
/// any other conversation. Outbound calling must be enabled for the application. Make one and keep it: it is safe
/// to share between requests, and holds the application's token between calls.
/// </summary>
/// <example>
/// <code>
/// var calls = new OutboundCalls(new OutboundCallsOptions
/// {
///     AccountId = "7", ApplicationId = "…", ClientId = "…", ClientSecret = "…",
/// });
/// var call = await calls.StartAsync(new OutboundCall { To = "+12145550100", From = "+12145550199" });
/// </code>
/// </example>
public sealed class OutboundCalls
{
    private readonly OutboundCallsOptions _options;
    private readonly HttpClient _http;
    private readonly string _url;
    private readonly string _authority;
    private readonly SemaphoreSlim _tokenLock = new(1, 1);
    private string _token;
    private DateTimeOffset _tokenExpires;

    /// <param name="options">The application, and its client id and secret.</param>
    /// <param name="httpClient">Sends the requests. Default: a client that gives up after fifteen seconds.</param>
    public OutboundCalls(OutboundCallsOptions options, HttpClient httpClient = null)
    {
        if (options == null) throw new ArgumentNullException(nameof(options));
        if (string.IsNullOrWhiteSpace(options.AccountId) || string.IsNullOrWhiteSpace(options.ApplicationId))
            throw new OutboundCallException("Set AccountId and ApplicationId: the bot that places the call.");
        if (options.TokenProvider == null && (string.IsNullOrWhiteSpace(options.ClientId) || string.IsNullOrWhiteSpace(options.ClientSecret)))
            throw new OutboundCallException("Set ClientId and ClientSecret, from the application's page in the portal (or TokenProvider).");

        var endpoint = string.IsNullOrWhiteSpace(options.Endpoint) ? OutboundCallsOptions.DefaultEndpoint : options.Endpoint;
        _options = options;
        _http = httpClient ?? new HttpClient { Timeout = TimeSpan.FromSeconds(15) };
        _url = $"{endpoint.TrimEnd('/')}/v1/accounts/{Uri.EscapeDataString(options.AccountId.Trim())}" +
               $"/applications/{Uri.EscapeDataString(options.ApplicationId.Trim())}/outbound/calls";
        _authority = (string.IsNullOrWhiteSpace(options.Authority) ? OutboundCallsOptions.DefaultAuthority : options.Authority).TrimEnd('/');
    }

    /// <summary>Starts the call and returns as soon as it is ringing out, not when it is answered.</summary>
    /// <exception cref="OutboundCallException">Veloquix did not start the call, or could not be reached.</exception>
    public async Task<StartedCall> StartAsync(OutboundCall call, CancellationToken cancellationToken = default)
    {
        if (call == null) throw new ArgumentNullException(nameof(call));
        if (string.IsNullOrWhiteSpace(call.To) || string.IsNullOrWhiteSpace(call.From))
            throw new OutboundCallException("To and From are both required: the number to call, and the bot's number to call from.");

        var body = new JsonObject
        {
            ["to"] = call.To,
            ["from"] = call.From,
            ["timeout"] = call.TimeoutSeconds,
            ["useAMD"] = call.DetectAnsweringMachine
        };
        if (!string.IsNullOrWhiteSpace(call.ActionName)) body["name"] = call.ActionName;
        var json = body.ToJsonString();

        var (status, text) = await Post(json, fresh: false, cancellationToken).ConfigureAwait(false);
        if (status == 401)
        {
            // The token may have been revoked or outlived its welcome: once more with a new one.
            (status, text) = await Post(json, fresh: true, cancellationToken).ConfigureAwait(false);
        }

        switch (status)
        {
            case 200:
            case 202:
                var started = Parse(text);
                var conversation = Words(started?["conversationId"]);
                if (string.IsNullOrEmpty(conversation))
                    throw new OutboundCallException("Veloquix answered without a conversation.", status);
                return new StartedCall(conversation, Words(started["connectionId"]));
            case 400:
                throw new OutboundCallException($"Veloquix did not start the call (400): {Clip(text)}", 400);
            case 401:
                throw new OutboundCallException("Veloquix refused the application's token (401). Check the client id and secret.", 401);
            case 403:
                throw new OutboundCallException("Veloquix refused the call (403): the client id and secret belong to a different application than AccountId and ApplicationId name.", 403);
            case 503:
                throw new OutboundCallException("Veloquix could not start the call right now (503). Try again shortly.", 503);
            default:
                throw new OutboundCallException($"Starting the call failed ({status}): {Clip(text)}", status);
        }
    }

    private async Task<(int Status, string Text)> Post(string json, bool fresh, CancellationToken cancellationToken)
    {
        using var request = new HttpRequestMessage(HttpMethod.Post, _url);
        request.Headers.Authorization = new AuthenticationHeaderValue("Bearer", await Bearer(fresh, cancellationToken).ConfigureAwait(false));
        request.Headers.Accept.Add(new MediaTypeWithQualityHeaderValue("application/json"));
        request.Content = new StringContent(json, Encoding.UTF8, "application/json");
        return await Send(request, cancellationToken).ConfigureAwait(false);
    }

    private async Task<string> Bearer(bool fresh, CancellationToken cancellationToken)
    {
        if (_options.TokenProvider != null)
            return await _options.TokenProvider(cancellationToken).ConfigureAwait(false);

        await _tokenLock.WaitAsync(cancellationToken).ConfigureAwait(false);
        try
        {
            if (!fresh && _token != null && _tokenExpires > DateTimeOffset.UtcNow) return _token;
            _token = null;

            using var request = new HttpRequestMessage(HttpMethod.Post, _authority + "/connect/token");
            request.Headers.Accept.Add(new MediaTypeWithQualityHeaderValue("application/json"));
            request.Content = new FormUrlEncodedContent(new Dictionary<string, string>
            {
                ["grant_type"] = "client_credentials",
                ["client_id"] = _options.ClientId,
                ["client_secret"] = _options.ClientSecret,
            });
            var (status, text) = await Send(request, cancellationToken).ConfigureAwait(false);

            var granted = Parse(text);
            var token = Words(granted?["access_token"]);
            if (status != 200 || string.IsNullOrEmpty(token))
            {
                var why = Words(granted?["error_description"]) ?? Words(granted?["error"]) ?? Clip(text);
                throw new OutboundCallException($"Veloquix would not issue a token for the application ({status}): {why}", status);
            }
            var seconds = granted["expires_in"]?.GetValueKind() == JsonValueKind.Number ? granted["expires_in"].GetValue<double>() : 300;
            // Renewed a minute early, so a token is never used in its last moments.
            _token = token;
            _tokenExpires = DateTimeOffset.UtcNow.AddSeconds(Math.Max(seconds - 60, 0));
            return token;
        }
        finally
        {
            _tokenLock.Release();
        }
    }

    private async Task<(int Status, string Text)> Send(HttpRequestMessage request, CancellationToken cancellationToken)
    {
        try
        {
            using var response = await _http.SendAsync(request, cancellationToken).ConfigureAwait(false);
            var text = await response.Content.ReadAsStringAsync(cancellationToken).ConfigureAwait(false);
            return ((int)response.StatusCode, text);
        }
        catch (Exception failure) when (failure is HttpRequestException || (failure is OperationCanceledException && !cancellationToken.IsCancellationRequested))
        {
            var origin = request.RequestUri.GetLeftPart(UriPartial.Authority);
            throw new OutboundCallException($"Veloquix could not be reached at {origin}: {failure.Message}", null, failure);
        }
    }

    private static JsonObject Parse(string text)
    {
        try
        {
            return string.IsNullOrWhiteSpace(text) ? null : JsonNode.Parse(text) as JsonObject;
        }
        catch (JsonException)
        {
            return null;
        }
    }

    private static string Words(JsonNode node) => node?.GetValueKind() == JsonValueKind.String ? node.GetValue<string>() : null;

    private static string Clip(string text)
    {
        var trimmed = (text ?? string.Empty).Trim();
        return trimmed.Length > 300 ? trimmed.Substring(0, 300) : trimmed;
    }
}

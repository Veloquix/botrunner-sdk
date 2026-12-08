using System;
using System.IO;
using System.Text.Json;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.Extensions.Logging;
using Microsoft.Extensions.Logging.Abstractions;
using Veloquix.BotRunner.Internal;

namespace Veloquix.BotRunner;

/// <summary>What to send back to BotRunner: an HTTP status and, on success, a JSON body.</summary>
public sealed record WebhookResult(int StatusCode, string Body)
{
    public const string ContentType = "application/json";
}

/// <summary>
/// Handles a webhook call from BotRunner without depending on a web framework: checks the caller, runs
/// your handler, and produces the reply. <c>MapBotRunner</c> uses this for ASP.NET Core; call it
/// yourself from anything else that can receive an HTTP POST, such as a serverless function.
/// </summary>
public sealed class BotRunnerWebhook
{
    private readonly BotRunnerOptions _options;
    private readonly TokenValidator _tokens;
    private readonly ILogger _logger;

    public BotRunnerWebhook(BotRunnerOptions options, ILogger<BotRunnerWebhook> logger = null)
        : this(options, logger, null)
    {
    }

    internal BotRunnerWebhook(BotRunnerOptions options, ILogger<BotRunnerWebhook> logger, Func<Uri, CancellationToken, Task<string>> fetchKeys)
    {
        ArgumentNullException.ThrowIfNull(options);
        options.Validate();

        _options = options;
        _logger = logger ?? NullLogger<BotRunnerWebhook>.Instance;
        _tokens = new TokenValidator(options, _logger, fetchKeys);
    }

    /// <summary>
    /// Processes one call. Pass the request's <c>Authorization</c> header and its body. Returns 401 when
    /// the caller is not BotRunner or the call is for another bot, 400 when the body is unreadable, and
    /// 200 with the reply otherwise. Exceptions from your handler are not caught.
    /// </summary>
    public async Task<WebhookResult> ProcessAsync(string authorizationHeader, Stream body, IBotHandler handler,
        CancellationToken cancellationToken = default)
    {
        ArgumentNullException.ThrowIfNull(body);
        ArgumentNullException.ThrowIfNull(handler);

        var caller = await _tokens.ValidateAsync(authorizationHeader, cancellationToken);
        if (caller == null)
        {
            return new WebhookResult(401, null);
        }

        Conversation conversation;
        try
        {
            var request = await JsonSerializer.DeserializeAsync<WebhookRequest>(body, Json.Wire, cancellationToken);
            conversation = new Conversation(request, caller.AccountId, caller.ApplicationId, _options.Messages);
        }
        catch (Exception ex) when (ex is JsonException or BotRunnerException)
        {
            _logger.LogWarning(ex, "BotRunner webhook refused: the request body could not be read.");
            return new WebhookResult(400, null);
        }

        await handler.HandleAsync(conversation, cancellationToken);
        return new WebhookResult(200, conversation.ToResponseJson());
    }
}

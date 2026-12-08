using System;

namespace Veloquix.BotRunner;

/// <summary>How the SDK recognizes calls from BotRunner that are meant for your bot.</summary>
public sealed class BotRunnerOptions
{
    /// <summary>Your Veloquix account id. Calls for any other account are refused.</summary>
    public string AccountId { get; set; }

    /// <summary>Your bot's application id. Calls for any other application are refused.</summary>
    public string ApplicationId { get; set; }

    /// <summary>
    /// Decides which calls to accept when one endpoint serves several bots: receives the call's account
    /// id and application id and returns true to accept it. Replaces the two fixed ids above.
    /// </summary>
    public Func<string, string, bool> Authorize { get; set; }

    /// <summary>Who issues BotRunner's credentials. Leave this alone unless Veloquix tells you otherwise.</summary>
    public string Authority { get; set; } = "https://auth.veloquix.com/";

    /// <summary>The bot's wording by key and language; see <see cref="Conversation.Text"/>.</summary>
    public MessageCatalog Messages { get; } = new();

    internal void Validate()
    {
        if (Authorize == null && (string.IsNullOrWhiteSpace(AccountId) || string.IsNullOrWhiteSpace(ApplicationId)))
        {
            throw new BotRunnerException("Set AccountId and ApplicationId (or Authorize) before starting the bot.");
        }

        if (!Uri.TryCreate(Authority, UriKind.Absolute, out var authority) || authority.Scheme != Uri.UriSchemeHttps)
        {
            throw new BotRunnerException("Authority must be an https URL.");
        }
    }

    internal bool Accepts(string accountId, string applicationId)
        => Authorize != null
            ? Authorize(accountId, applicationId)
            : string.Equals(AccountId, accountId, StringComparison.OrdinalIgnoreCase)
              && string.Equals(ApplicationId, applicationId, StringComparison.OrdinalIgnoreCase);
}

using System.Collections.Generic;

namespace Veloquix.BotRunner;

/// <summary>
/// The bot's wording, by message key and language, so one bot can serve several languages. Fill it once
/// at startup and read from it with <see cref="Conversation.Text"/>.
/// </summary>
public sealed class MessageCatalog
{
    private readonly Dictionary<string, Dictionary<string, string>> _messages = [];

    /// <summary>Adds or replaces the wording of one message in one language.</summary>
    public MessageCatalog Add(string key, string languageCode, string text)
    {
        if (!_messages.TryGetValue(key, out var byLanguage))
        {
            byLanguage = [];
            _messages[key] = byLanguage;
        }

        byLanguage[languageCode] = text;
        return this;
    }

    /// <summary>Adds or replaces one message in several languages at once, keyed by language code.</summary>
    public MessageCatalog Add(string key, IReadOnlyDictionary<string, string> textByLanguage)
    {
        foreach (var (languageCode, text) in textByLanguage)
        {
            Add(key, languageCode, text);
        }

        return this;
    }

    /// <summary>The wording of a message in a language, or null when there is none.</summary>
    public string Find(string key, string languageCode)
        => _messages.TryGetValue(key, out var byLanguage) && byLanguage.TryGetValue(languageCode, out var text) ? text : null;
}

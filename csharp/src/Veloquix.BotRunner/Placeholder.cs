namespace Veloquix.BotRunner;

/// <summary>
/// Builds placeholders that BotRunner fills in wherever it speaks, sends, or prompts with your text.
/// </summary>
public static class Placeholder
{
    /// <summary>Replaced with the conversation variable's value; an unknown variable becomes empty.</summary>
    public static string Variable(string name) => $"$V{{{name}}}";

    /// <summary>
    /// Replaced with the application secret's value, which is then masked out of the transcript.
    /// An unknown secret becomes empty.
    /// </summary>
    public static string Secret(string name) => $"$S{{{name}}}";
}

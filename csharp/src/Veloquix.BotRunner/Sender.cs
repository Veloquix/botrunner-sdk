using System;
using Veloquix.BotRunner.Internal;

namespace Veloquix.BotRunner;

/// <summary>
/// Who is on the other end of a web chat, email or text conversation, refreshed from every message they
/// send. The identity members are only filled in when <see cref="IsVerified"/> is true; everything else
/// is supplied by the sender and proves nothing about who they are.
/// </summary>
public sealed class Sender
{
    private readonly Variables _variables;

    internal Sender(Variables variables)
    {
        _variables = variables;
    }

    /// <summary>True when the message carried an identity that was verified before it reached the bot.</summary>
    public bool IsVerified => string.Equals(_variables[WellKnown.UserVerified], "true", StringComparison.OrdinalIgnoreCase);
    public string Id => _variables[WellKnown.UserId];
    public string Name => _variables[WellKnown.UserName];
    public string Email => _variables[WellKnown.UserEmail];
    public string Phone => _variables[WellKnown.UserPhone];
    public string Locale => _variables[WellKnown.UserLocale];

    /// <summary>One of the verified user's extra attributes, or null.</summary>
    public string Attribute(string name) => _variables[WellKnown.UserAttributePrefix + name];

    /// <summary>How the message arrived, e.g. <c>webchat</c>, <c>email</c>, <c>sms</c>.</summary>
    public string Channel => _variables[WellKnown.SenderChannel];
    /// <summary>Where it came from: the email address, the phone number, or the web chat's id.</summary>
    public string Address => _variables[WellKnown.SenderAddress];
    /// <summary>The email subject, when there is one.</summary>
    public string Subject => _variables[WellKnown.SenderSubject];
    /// <summary>The code the person typed in before the chat opened, when the chat asked for one.</summary>
    public string Code => _variables[WellKnown.SenderCode];
    /// <summary>The page the web chat was opened on, without query string.</summary>
    public string PageUrl => _variables[WellKnown.PageUrl];
    public string PageSource => _variables[WellKnown.PageSource];
    public string PagePath => _variables[WellKnown.PagePath];
}

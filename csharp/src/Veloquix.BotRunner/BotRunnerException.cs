using System;

namespace Veloquix.BotRunner;

/// <summary>Thrown when the SDK is misconfigured or BotRunner refuses a request.</summary>
public class BotRunnerException : Exception
{
    public BotRunnerException(string message) : base(message) { }
    public BotRunnerException(string message, Exception innerException) : base(message, innerException) { }
}

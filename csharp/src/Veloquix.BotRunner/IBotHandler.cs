using System;
using System.Collections.Generic;
using System.Threading;
using System.Threading.Tasks;
using Veloquix.BotRunner.Events;

namespace Veloquix.BotRunner;

/// <summary>
/// Your bot. BotRunner calls it every time something happens in a conversation; look at
/// <see cref="Conversation.Event"/>, queue what should happen next on the conversation, and return.
/// </summary>
public interface IBotHandler
{
    Task HandleAsync(Conversation conversation, CancellationToken cancellationToken);
}

/// <summary>
/// A handler that sends each turn to the function registered for it, so a larger bot does not become
/// one long switch. Routes are tried in this order: by event type, by the name of the last action, then
/// the fallback.
/// </summary>
public class BotRouter : IBotHandler
{
    private readonly List<(Type EventType, Func<Conversation, CancellationToken, Task> Handler)> _byEvent = [];
    private readonly Dictionary<string, Func<Conversation, CancellationToken, Task>> _byAction = [];
    private Func<Conversation, CancellationToken, Task> _start;
    private Func<Conversation, CancellationToken, Task> _fallback;

    /// <summary>Handles the first turn of a conversation, before any action has run.</summary>
    public BotRouter OnStart(Func<Conversation, CancellationToken, Task> handler)
    {
        _start = handler;
        return this;
    }

    /// <summary>Handles every event of the given type, whatever the last action was.</summary>
    public BotRouter OnEvent<TEvent>(Func<Conversation, CancellationToken, Task> handler) where TEvent : BotEvent
    {
        _byEvent.Add((typeof(TEvent), handler));
        return this;
    }

    /// <summary>Handles what follows the action with this name, e.g. the answer to a question.</summary>
    public BotRouter On(string actionName, Func<Conversation, CancellationToken, Task> handler)
    {
        _byAction[actionName] = handler;
        return this;
    }

    /// <summary>Handles anything no other route matched.</summary>
    public BotRouter Otherwise(Func<Conversation, CancellationToken, Task> handler)
    {
        _fallback = handler;
        return this;
    }

    /// <summary>Runs the first route that matches the turn; does nothing when none does.</summary>
    public Task HandleAsync(Conversation conversation, CancellationToken cancellationToken)
    {
        foreach (var (eventType, handler) in _byEvent)
        {
            if (eventType.IsInstanceOfType(conversation.Event))
            {
                return handler(conversation, cancellationToken);
            }
        }

        if (conversation.LastAction == null && _start != null)
        {
            return _start(conversation, cancellationToken);
        }

        if (conversation.LastAction != null && _byAction.TryGetValue(conversation.LastAction, out var byAction))
        {
            return byAction(conversation, cancellationToken);
        }

        return _fallback?.Invoke(conversation, cancellationToken) ?? Task.CompletedTask;
    }
}

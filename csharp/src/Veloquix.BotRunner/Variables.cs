using System;
using System.Collections;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using System.Text.Json;
using Veloquix.BotRunner.Internal;

namespace Veloquix.BotRunner;

/// <summary>
/// The conversation's variables: named text values that BotRunner keeps for the life of the conversation
/// and hands back on every event. Read and write them freely; the SDK works out what changed and
/// reports it with your response.
/// </summary>
public sealed class Variables : IEnumerable<KeyValuePair<string, string>>
{
    private readonly Dictionary<string, WireVariable> _original;
    private readonly Dictionary<string, WireVariable> _current;

    internal Variables(Dictionary<string, WireVariable> original)
    {
        _original = (original ?? []).Where(v => v.Value != null).ToDictionary(v => v.Key, v => v.Value.Copy());
        _current = _original.ToDictionary(v => v.Key, v => v.Value.Copy());
    }

    /// <summary>Gets a value (null when it is not set) or sets one. Setting null removes the variable.</summary>
    public string this[string name]
    {
        get => _current.TryGetValue(name, out var variable) ? variable.Value : null;
        set
        {
            if (value == null)
            {
                _current.Remove(name);
            }
            else if (_current.TryGetValue(name, out var existing))
            {
                existing.Value = value;
            }
            else
            {
                _current[name] = new WireVariable { Value = value };
            }
        }
    }

    public int Count => _current.Count;

    public IReadOnlyCollection<string> Names => _current.Keys;

    /// <summary>Whether the variable is set.</summary>
    public bool Contains(string name) => _current.ContainsKey(name);

    /// <summary>Gets a value, or <paramref name="fallback"/> when it is not set.</summary>
    public string Get(string name, string fallback = null) => this[name] ?? fallback;

    /// <summary>
    /// Gets a value converted to <typeparamref name="T"/>: numbers, booleans and other simple types are
    /// parsed from their text, anything else is read as JSON. Returns the default when it is not set.
    /// </summary>
    public T Get<T>(string name) => TryGet<T>(name, out var value) ? value : default;

    /// <summary>The same as <see cref="Get{T}(string)"/>, reporting whether the variable was set and readable.</summary>
    public bool TryGet<T>(string name, out T value)
    {
        value = default;
        var text = this[name];
        if (text == null)
        {
            return false;
        }

        try
        {
            var type = Nullable.GetUnderlyingType(typeof(T)) ?? typeof(T);
            if (type == typeof(string))
            {
                value = (T)(object)text;
            }
            else if (type == typeof(Guid))
            {
                value = (T)(object)Guid.Parse(text);
            }
            else if (type.IsEnum)
            {
                value = (T)Enum.Parse(type, text, ignoreCase: true);
            }
            else if (type.IsPrimitive || type == typeof(decimal))
            {
                value = (T)Convert.ChangeType(text, type, CultureInfo.InvariantCulture);
            }
            else
            {
                value = JsonSerializer.Deserialize<T>(text, Json.Variables);
            }

            return true;
        }
        catch (Exception ex) when (ex is FormatException or InvalidCastException or OverflowException or JsonException or ArgumentException)
        {
            return false;
        }
    }

    /// <summary>
    /// Sets a value. A sensitive value is kept out of transcripts and logs; <paramref name="shareWithAgent"/>
    /// shows it to a human agent the conversation is handed to (never when sensitive).
    /// </summary>
    public void Set(string name, string value, bool sensitive = false, bool shareWithAgent = false)
    {
        if (value == null)
        {
            _current.Remove(name);
            return;
        }

        _current[name] = new WireVariable { Value = value, IsSensitive = sensitive, AvailableToAgent = shareWithAgent };
    }

    /// <summary>
    /// Sets a value of any type: simple types are stored as plain text, anything else as JSON. Read it
    /// back with <see cref="Get{T}(string)"/>.
    /// </summary>
    public void Set<T>(string name, T value, bool sensitive = false, bool shareWithAgent = false)
        => Set(name, ToText(value), sensitive, shareWithAgent);

    /// <summary>Removes a variable; returns false when it was not set.</summary>
    public bool Remove(string name) => _current.Remove(name);

    /// <summary>Whether the variable is marked sensitive.</summary>
    public bool IsSensitive(string name) => _current.TryGetValue(name, out var variable) && variable.IsSensitive;

    /// <summary>Whether the variable is shown to a human agent on handoff.</summary>
    public bool IsSharedWithAgent(string name) => _current.TryGetValue(name, out var variable) && variable.AvailableToAgent;

    public IEnumerator<KeyValuePair<string, string>> GetEnumerator()
        => _current.Select(v => new KeyValuePair<string, string>(v.Key, v.Value.Value)).GetEnumerator();

    IEnumerator IEnumerable.GetEnumerator() => GetEnumerator();

    internal List<string> RemovedNames() => _original.Keys.Where(name => !_current.ContainsKey(name)).ToList();

    internal Dictionary<string, WireVariable> Changed()
        => _current
            .Where(v => !_original.TryGetValue(v.Key, out var before) || !before.SameAs(v.Value))
            .ToDictionary(v => v.Key, v => v.Value.Copy());

    private static string ToText<T>(T value)
        => value switch
        {
            null => null,
            string text => text,
            bool flag => flag ? "true" : "false",
            Guid id => id.ToString(),
            Enum member => member.ToString(),
            IFormattable number when value.GetType().IsPrimitive || value is decimal => number.ToString(null, CultureInfo.InvariantCulture),
            _ => JsonSerializer.Serialize(value, Json.Variables)
        };
}

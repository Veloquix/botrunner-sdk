using System.Collections;
using System.Collections.Generic;
using System.Linq;

namespace Veloquix.BotRunner;

/// <summary>
/// The conversation's tags: short labels for reporting and searching, such as "billing" or "escalated".
/// Add and remove them freely; the SDK reports what changed with your response.
/// </summary>
public sealed class Tags : IEnumerable<string>
{
    private readonly List<string> _original;
    private readonly List<string> _current;

    internal Tags(IEnumerable<string> original)
    {
        _original = (original ?? []).ToList();
        _current = _original.Distinct().ToList();
    }

    public int Count => _current.Count;

    /// <summary>Whether the conversation has the tag.</summary>
    public bool Contains(string tag) => _current.Contains(tag);

    /// <summary>Adds a tag; adding one that is already there does nothing.</summary>
    public void Add(string tag)
    {
        if (!string.IsNullOrWhiteSpace(tag) && !_current.Contains(tag))
        {
            _current.Add(tag);
        }
    }

    /// <summary>Removes a tag; returns false when it was not there.</summary>
    public bool Remove(string tag) => _current.Remove(tag);

    public IEnumerator<string> GetEnumerator() => _current.GetEnumerator();

    IEnumerator IEnumerable.GetEnumerator() => GetEnumerator();

    internal List<string> Added() => _current.Where(tag => !_original.Contains(tag)).ToList();

    // Every copy of a removed tag is named so none is left behind.
    internal List<string> Removed() => _original.Where(tag => !_current.Contains(tag)).ToList();
}

using System;
using System.Collections.Generic;
using System.Linq;

namespace Veloquix.BotRunner;

/// <summary>How confidently a run of digits could be read as a date.</summary>
public enum DateParseResult
{
    /// <summary>Exactly one date fits.</summary>
    Resolved,
    /// <summary>Two dates fit; ask the person which one they meant.</summary>
    Indeterminate,
    /// <summary>No date fits.</summary>
    Unparseable
}

/// <summary>The outcome of <see cref="DateParsing.FromDigits"/>.</summary>
public class DateParseOutput
{
    public DateParseResult Result { get; init; }

    /// <summary>The date when resolved, or the first reading when indeterminate.</summary>
    public DateOnly Date { get; init; }

    /// <summary>The second reading when indeterminate.</summary>
    public DateOnly Alternate { get; init; }
}

/// <summary>
/// Speech recognition tends to drop the separators out of a spoken date ("3/22/84" arrives as "32284").
/// This turns the bare digits back into a date, in US order (month, day, year).
/// </summary>
public static class DateParsing
{
    /// <summary>
    /// Reads a digits-only date such as <c>32284</c> or <c>03221984</c>. Whitespace is ignored; any other
    /// non-digit makes the text unparseable. Every reading must be a real date between
    /// <paramref name="earliest"/> and <paramref name="latest"/>, which default to the last 120 years up to
    /// today (suited to a date of birth). A two-digit year becomes the latest year ending in those digits
    /// that does not pass <paramref name="latest"/>.
    /// </summary>
    public static DateParseOutput FromDigits(string text, DateOnly? earliest = null, DateOnly? latest = null)
    {
        if (string.IsNullOrWhiteSpace(text))
        {
            return Unparseable;
        }

        var digits = new string(text.Where(c => !char.IsWhiteSpace(c)).ToArray());
        if (!digits.All(char.IsAsciiDigit))
        {
            return Unparseable;
        }

        var max = latest ?? DateOnly.FromDateTime(DateTime.Today);
        var min = earliest ?? max.AddYears(-120);

        var readings = Splits(digits.Length)
            .Select(split => Read(digits, split, min, max))
            .Where(date => date != null)
            .Select(date => date.Value)
            .Distinct()
            .OrderBy(date => date.Month)
            .ToList();

        return readings.Count switch
        {
            1 => new DateParseOutput { Result = DateParseResult.Resolved, Date = readings[0] },
            2 => new DateParseOutput { Result = DateParseResult.Indeterminate, Date = readings[0], Alternate = readings[1] },
            _ => Unparseable
        };
    }

    private static DateParseOutput Unparseable => new() { Result = DateParseResult.Unparseable };

    private static IEnumerable<(int Month, int Day, int Year)> Splits(int length)
        => length switch
        {
            4 => [(1, 1, 2)],
            5 => [(1, 2, 2), (2, 1, 2)],
            6 => [(2, 2, 2), (1, 1, 4)],
            7 => [(1, 2, 4), (2, 1, 4)],
            8 => [(2, 2, 4)],
            _ => []
        };

    private static DateOnly? Read(string digits, (int Month, int Day, int Year) split, DateOnly min, DateOnly max)
    {
        var month = int.Parse(digits.Substring(0, split.Month));
        var day = int.Parse(digits.Substring(split.Month, split.Day));
        var year = int.Parse(digits.Substring(split.Month + split.Day, split.Year));

        if (split.Year == 4)
        {
            return InRange(Build(year, month, day), min, max);
        }

        // Two-digit year: this century's, unless that lands past the latest allowed date.
        var century = max.Year / 100 * 100;
        var date = Build(century + year, month, day);
        if (date > max)
        {
            date = Build(century - 100 + year, month, day);
        }

        return InRange(date, min, max);
    }

    private static DateOnly? Build(int year, int month, int day)
        => year is >= 1 and <= 9999 && month is >= 1 and <= 12 && day >= 1 && day <= DateTime.DaysInMonth(year, month)
            ? new DateOnly(year, month, day)
            : null;

    private static DateOnly? InRange(DateOnly? date, DateOnly min, DateOnly max)
        => date >= min && date <= max ? date : null;
}

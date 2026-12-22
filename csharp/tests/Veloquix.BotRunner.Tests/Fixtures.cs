using System;
using System.IO;
using System.Text.Json.Nodes;
using Xunit;

namespace Veloquix.BotRunner.Tests;

/// <summary>Reads the shared fixtures in <c>spec/fixtures</c> that every language's SDK is tested against.</summary>
internal static class Fixtures
{
    private static readonly string OutputRoot = Path.Combine(AppContext.BaseDirectory, "fixtures");

    public static string Read(string name) => File.ReadAllText(Path.Combine(OutputRoot, name));

    public static string ReadSpec(string name) => File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "spec", name));

    /// <summary>
    /// Compares a response with its fixture as JSON, ignoring formatting and property order. Run the
    /// tests with <c>UPDATE_FIXTURES</c> set to the repository's <c>spec/fixtures</c> path to rewrite them.
    /// </summary>
    public static void AssertMatches(string name, string actualJson)
    {
        var actual = JsonNode.Parse(actualJson);
        var update = Environment.GetEnvironmentVariable("UPDATE_FIXTURES");
        if (!string.IsNullOrWhiteSpace(update))
        {
            var options = new System.Text.Json.JsonSerializerOptions
            {
                WriteIndented = true,
                Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping
            };
            File.WriteAllText(Path.Combine(update, name), actual.ToJsonString(options) + "\n");
            return;
        }

        var expected = JsonNode.Parse(Read(name));
        Assert.True(JsonNode.DeepEquals(expected, actual), $"{name} differs.\nExpected: {expected}\nActual: {actual}");
    }
}

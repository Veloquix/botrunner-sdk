using System;
using System.Linq;
using System.Text.Json;
using System.Text.Json.Nodes;
using Veloquix.BotRunner.Actions;
using Veloquix.BotRunner.Internal;
using Xunit;

namespace Veloquix.BotRunner.Tests;

public class HelperTests
{
    [Fact]
    public void Secrets_OpenWithTheConversationKey()
    {
        var fixture = JsonNode.Parse(Fixtures.Read("secrets.json"));
        var key = (string)fixture["key"];

        foreach (var secret in fixture["secrets"].AsArray())
        {
            Assert.Equal((string)secret["value"], SecretCipher.Open(key, (string)secret["name"], (string)secret["sealed"]));
        }

        var wrong = fixture["wrongName"];
        Assert.Throws<BotRunnerException>(() => SecretCipher.Open(key, (string)wrong["name"], (string)wrong["sealed"]));
    }

    [Fact]
    public void Dates_MatchTheSharedVectors()
    {
        foreach (var vector in JsonNode.Parse(Fixtures.Read("dates.json")).AsArray())
        {
            var text = (string)vector["text"];
            DateOnly? earliest = vector["earliest"] == null ? null : DateOnly.Parse((string)vector["earliest"]);
            var output = DateParsing.FromDigits(text, earliest, DateOnly.Parse((string)vector["latest"]));

            Assert.True((string)vector["result"] == output.Result.ToString(), $"'{text}' result");
            if (vector["date"] != null)
            {
                Assert.True((string)vector["date"] == output.Date.ToString("yyyy-MM-dd"), $"'{text}' date");
            }

            if (vector["alternate"] != null)
            {
                Assert.True((string)vector["alternate"] == output.Alternate.ToString("yyyy-MM-dd"), $"'{text}' alternate");
            }
        }
    }

    [Fact]
    public void Languages_MatchTheSharedCatalog()
    {
        var expected = JsonNode.Parse(Fixtures.Read("../languages.json")).AsArray()
            .SelectMany(language => language["variants"].AsArray().Select(variant => (string)variant["code"]))
            .OrderBy(code => code, StringComparer.Ordinal)
            .ToList();

        var actual = typeof(Languages).GetNestedTypes()
            .SelectMany(group => group.GetFields())
            .Select(field => (string)field.GetValue(null))
            .OrderBy(code => code, StringComparer.Ordinal)
            .ToList();

        Assert.Equal(expected, actual);
    }

    [Fact]
    public void EveryActionAndPartIsRegisteredForSerialization()
    {
        Type[] bases =
        [
            typeof(BotAction), typeof(AllowedInput), typeof(Tool), typeof(OutcomeData), typeof(Trigger),
            typeof(ConversationStrategy), typeof(Prompt), typeof(Documentation)
        ];

        foreach (var baseType in bases)
        {
            var registered = baseType.GetCustomAttributes(typeof(System.Text.Json.Serialization.JsonDerivedTypeAttribute), false)
                .Cast<System.Text.Json.Serialization.JsonDerivedTypeAttribute>()
                .Select(attribute => attribute.DerivedType)
                .ToHashSet();

            var concrete = baseType.Assembly.GetTypes().Where(type => !type.IsAbstract && baseType.IsAssignableFrom(type));
            Assert.All(concrete, type => Assert.True(registered.Contains(type), $"{type.Name} is not registered on {baseType.Name}"));
        }
    }

    [Fact]
    public void Enums_UseBotRunnerNames()
    {
        Assert.Equal("\"SMS\"", JsonSerializer.Serialize(ChannelType.Sms, Json.Wire));
        Assert.Equal("\"DTMFAllowed\"", JsonSerializer.Serialize(InputMode.Keypad, Json.Wire));
        Assert.Equal(ChannelType.Sms, JsonSerializer.Deserialize<ChannelType>("\"sms\"", Json.Wire));
    }
}

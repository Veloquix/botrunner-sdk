using System.Linq;
using System.Text.Json.Nodes;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.Extensions.Logging.Abstractions;
using Veloquix.BotRunner.Internal;
using Xunit;

namespace Veloquix.BotRunner.Tests;

/// <summary>The shared cases in <c>spec/fixtures/tokens.json</c>: which tokens are accepted, and on what evidence.</summary>
public class TokenTests
{
    private static readonly JsonNode Fixture = JsonNode.Parse(Fixtures.Read("tokens.json"));

    public static TheoryData<string> Cases => [.. Fixture["cases"].AsArray().Select(entry => (string)entry["name"])];

    [Theory]
    [MemberData(nameof(Cases))]
    public async Task SharedCase(string name)
    {
        var entry = Fixture["cases"].AsArray().Single(candidate => (string)candidate["name"] == name);
        var fetches = 0;
        var validator = new TokenValidator(new BotRunnerOptions { AccountId = "1001", ApplicationId = "app-1" }, NullLogger.Instance, (_, _) =>
        {
            fetches++;
            return Task.FromResult(Fixture["keys"].ToJsonString());
        }, (string)Fixture["authority"]);

        var caller = await validator.ValidateAsync("Bearer " + (string)entry["token"], CancellationToken.None);

        Assert.Equal((bool)entry["accepted"], caller != null);
        Assert.Equal((bool)entry["mayFetchKeys"], fetches > 0);
    }

    [Fact]
    public async Task TheAuthorityInTheFixtureIsNotTrustedOutsideTheTests()
    {
        var validator = new TokenValidator(new BotRunnerOptions { AccountId = "1001", ApplicationId = "app-1" }, NullLogger.Instance,
            (_, _) => Task.FromResult(Fixture["keys"].ToJsonString()));

        Assert.Null(await validator.ValidateAsync("Bearer " + (string)Fixture["cases"][0]["token"], CancellationToken.None));
    }

    [Fact]
    public void ShipsTheAuthorityInTheSpec()
        => Assert.Equal(Fixtures.ReadSpec("ca.crt").Trim().ReplaceLineEndings(), SigningCertificate.Authority.ReplaceLineEndings());
}

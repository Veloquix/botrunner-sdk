using System;
using System.Collections.Generic;
using System.IO;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json.Nodes;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.IdentityModel.JsonWebTokens;
using Microsoft.IdentityModel.Tokens;
using Xunit;

namespace Veloquix.BotRunner.Tests;

public class WebhookTests
{
    private const string Issuer = "https://auth.veloquix.com/";
    private static readonly RsaSecurityKey SigningKey = new(RSA.Create(2048)) { KeyId = "test-key" };
    private static readonly RsaSecurityKey OtherKey = new(RSA.Create(2048)) { KeyId = "test-key" };

    private readonly BotRouter _bot = new BotRouter().Otherwise((conversation, _) =>
    {
        conversation.Say("greeting", "Hello!");
        return Task.CompletedTask;
    });

    private int _keyFetches;

    private BotRunnerWebhook Webhook(Action<BotRunnerOptions> configure = null)
    {
        var options = new BotRunnerOptions { AccountId = "1001", ApplicationId = "App-1" };
        configure?.Invoke(options);

        var keys = new JsonWebKeySet();
        keys.Keys.Add(JsonWebKeyConverter.ConvertFromRSASecurityKey(new RsaSecurityKey(SigningKey.Rsa.ExportParameters(false)) { KeyId = SigningKey.KeyId }));
        var json = System.Text.Json.JsonSerializer.Serialize(keys);

        return new BotRunnerWebhook(options, null, (url, _) =>
        {
            _keyFetches++;
            Assert.Equal("https://auth.veloquix.com/.well-known/jwks", url.ToString());
            return Task.FromResult(json);
        });
    }

    private static string Token(string accountId = "1001", string applicationId = "app-1", string issuer = Issuer,
        DateTime? expires = null, RsaSecurityKey key = null)
        => "Bearer " + new JsonWebTokenHandler().CreateToken(new SecurityTokenDescriptor
        {
            Issuer = issuer,
            Claims = new Dictionary<string, object> { ["AccountId"] = accountId, ["ApplicationId"] = applicationId },
            NotBefore = (expires ?? DateTime.UtcNow.AddMinutes(5)).AddMinutes(-10),
            Expires = expires ?? DateTime.UtcNow.AddMinutes(5),
            SigningCredentials = new SigningCredentials(key ?? SigningKey, SecurityAlgorithms.RsaSha256)
        });

    private static Stream Body(string name = "requests/call-received.json")
        => new MemoryStream(Encoding.UTF8.GetBytes(Fixtures.Read(name)));

    [Fact]
    public async Task ValidCall_RunsTheBotAndReplies()
    {
        var result = await Webhook().ProcessAsync(Token(), Body(), _bot);

        Assert.Equal(200, result.StatusCode);
        var response = JsonNode.Parse(result.Body);
        Assert.Equal("Talk", (string)response["actions"][0]["type"]);
        Assert.Equal("Hello!", (string)response["actions"][0]["message"]);
        Assert.Equal("00000000-0000-0000-0000-000000000001", (string)response["conversationId"]);
    }

    [Fact]
    public async Task HandlerSeesWhoTheCallIsFor()
    {
        Conversation seen = null;
        var bot = new BotRouter().Otherwise((conversation, _) =>
        {
            seen = conversation;
            return Task.CompletedTask;
        });

        await Webhook().ProcessAsync(Token(), Body(), bot);

        Assert.Equal("1001", seen.AccountId);
        Assert.Equal("app-1", seen.ApplicationId);
    }

    [Fact]
    public async Task KeysAreFetchedOnceAndReused()
    {
        var webhook = Webhook();

        await webhook.ProcessAsync(Token(), Body(), _bot);
        await webhook.ProcessAsync(Token(), Body(), _bot);

        Assert.Equal(1, _keyFetches);
    }

    [Theory]
    [InlineData(null)]
    [InlineData("")]
    [InlineData("Basic abc")]
    [InlineData("Bearer not-a-token")]
    public async Task MissingOrMalformedToken_IsRefused(string header)
        => Assert.Equal(401, (await Webhook().ProcessAsync(header, Body(), _bot)).StatusCode);

    [Fact]
    public async Task WrongAccountOrApplication_IsRefused()
    {
        Assert.Equal(401, (await Webhook().ProcessAsync(Token(accountId: "2002"), Body(), _bot)).StatusCode);
        Assert.Equal(401, (await Webhook().ProcessAsync(Token(applicationId: "app-2"), Body(), _bot)).StatusCode);
    }

    [Fact]
    public async Task WrongIssuerExpiredOrForged_IsRefused()
    {
        Assert.Equal(401, (await Webhook().ProcessAsync(Token(issuer: "https://auth.example.test/"), Body(), _bot)).StatusCode);
        Assert.Equal(401, (await Webhook().ProcessAsync(Token(expires: DateTime.UtcNow.AddHours(-1)), Body(), _bot)).StatusCode);
        Assert.Equal(401, (await Webhook().ProcessAsync(Token(key: OtherKey), Body(), _bot)).StatusCode);
    }

    [Fact]
    public async Task BothNamesOfTheDefaultIssuer_AreAccepted()
    {
        Assert.Equal(200, (await Webhook().ProcessAsync(Token(issuer: "https://auth.live.veloquix.com"), Body(), _bot)).StatusCode);
        Assert.Equal(200, (await Webhook().ProcessAsync(Token(issuer: "https://auth.veloquix.com"), Body(), _bot)).StatusCode);
    }

    [Fact]
    public async Task Authorize_ReplacesTheFixedIds()
    {
        var webhook = Webhook(options => options.Authorize = (accountId, applicationId) => accountId == "2002" && applicationId == "app-9");

        Assert.Equal(200, (await webhook.ProcessAsync(Token("2002", "app-9"), Body(), _bot)).StatusCode);
        Assert.Equal(401, (await webhook.ProcessAsync(Token(), Body(), _bot)).StatusCode);
    }

    [Fact]
    public async Task UnreadableBody_IsABadRequest()
    {
        var result = await Webhook().ProcessAsync(Token(), new MemoryStream(Encoding.UTF8.GetBytes("{ nope")), _bot);

        Assert.Equal(400, result.StatusCode);
    }

    [Fact]
    public void MissingConfiguration_FailsAtStartup()
    {
        Assert.Throws<BotRunnerException>(() => new BotRunnerWebhook(new BotRunnerOptions()));
        Assert.Throws<BotRunnerException>(() => new BotRunnerWebhook(new BotRunnerOptions { AccountId = "1", ApplicationId = "2", Authority = "http://plain.example.test" }));
    }
}

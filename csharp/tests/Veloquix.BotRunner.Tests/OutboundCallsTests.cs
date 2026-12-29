using System;
using System.Collections.Generic;
using System.Linq;
using System.Net;
using System.Net.Http;
using System.Text;
using System.Text.Json.Nodes;
using System.Threading;
using System.Threading.Tasks;
using Xunit;

namespace Veloquix.BotRunner.Tests;

/// <summary>
/// Starting a call from your own code, against <c>spec/fixtures/outbound-calls.json</c>: what is sent, what each
/// answer becomes, and how the application's token is fetched and kept.
/// </summary>
public class OutboundCallsTests
{
    private const string Endpoint = "https://calls.example";
    private const string Authority = "https://auth.example";
    private static readonly JsonNode Spec = JsonNode.Parse(Fixtures.Read("outbound-calls.json"));

    private static OutboundCalls CallsFor(Veloquix veloquix) => new(new OutboundCallsOptions
    {
        AccountId = (string)Spec["accountId"],
        ApplicationId = (string)Spec["applicationId"],
        ClientId = (string)Spec["clientId"],
        ClientSecret = (string)Spec["clientSecret"],
        Endpoint = Endpoint,
        Authority = Authority,
    }, new HttpClient(veloquix));

    private static OutboundCall CallFrom(JsonNode spec)
    {
        var call = new OutboundCall { To = (string)spec["to"], From = (string)spec["from"] };
        if (spec["timeoutSeconds"] != null) call.TimeoutSeconds = (int)spec["timeoutSeconds"];
        if (spec["detectAnsweringMachine"] != null) call.DetectAnsweringMachine = (bool)spec["detectAnsweringMachine"];
        if (spec["actionName"] != null) call.ActionName = (string)spec["actionName"];
        return call;
    }

    [Fact]
    public async Task EachCall_IsSentAsTheFixtureSays()
    {
        foreach (var spec in Spec["calls"].AsArray())
        {
            var veloquix = new Veloquix();
            await CallsFor(veloquix).StartAsync(CallFrom(spec));

            var sent = Assert.Single(veloquix.Calls);
            Assert.Equal(Endpoint + (string)Spec["path"], sent.Url);
            Assert.Equal("Bearer token-1", sent.Authorization);
            Assert.True(JsonNode.DeepEquals(spec["body"], JsonNode.Parse(sent.Body)), $"{spec["name"]}: sent {sent.Body}");
        }
    }

    [Fact]
    public async Task EachAnswer_BecomesWhatTheFixtureSays()
    {
        foreach (var answer in Spec["answers"].AsArray())
        {
            var veloquix = new Veloquix { Status = (int)answer["status"], Body = (string)answer["body"] };
            var calls = CallsFor(veloquix);
            var call = CallFrom(Spec["calls"][0]);

            if (answer["errorStatus"] == null)
            {
                var started = await calls.StartAsync(call);
                Assert.Equal((string)answer["conversationId"], started.ConversationId);
                Assert.Equal((string)answer["connectionId"], started.ConnectionId);
                continue;
            }

            var refused = await Assert.ThrowsAsync<OutboundCallException>(() => calls.StartAsync(call));
            Assert.Equal((int)answer["errorStatus"], refused.Status);
            Assert.Contains((string)answer["errorContains"], refused.Message);
        }
    }

    [Fact]
    public async Task TheToken_IsAskedForOnce_AsTheFixtureSays_AndKept()
    {
        var veloquix = new Veloquix();
        var calls = CallsFor(veloquix);
        await calls.StartAsync(CallFrom(Spec["calls"][0]));
        await calls.StartAsync(CallFrom(Spec["calls"][0]));

        var asked = Assert.Single(veloquix.TokenRequests);
        Assert.Equal(Authority + (string)Spec["tokenPath"], asked.Url);
        var form = asked.Body.Split('&').Select(pair => pair.Split('=')).ToDictionary(pair => pair[0], pair => Uri.UnescapeDataString(pair[1]));
        foreach (var field in Spec["tokenForm"].AsObject()) Assert.Equal((string)field.Value, form[field.Key]);
        Assert.Equal(2, veloquix.Calls.Count);
    }

    [Fact]
    public async Task ARefusedToken_IsReplacedOnce_ThenTheCallGoesThrough()
    {
        var veloquix = new Veloquix { RefuseFirstToken = true };
        var started = await CallsFor(veloquix).StartAsync(CallFrom(Spec["calls"][0]));

        Assert.NotNull(started.ConversationId);
        Assert.Equal(2, veloquix.TokenRequests.Count);
        Assert.Equal(["Bearer token-1", "Bearer token-2"], veloquix.Calls.Select(call => call.Authorization));
    }

    [Fact]
    public async Task ATokenThatIsNeverAccepted_IsAnError_NotALoop()
    {
        var veloquix = new Veloquix { Status = 401, Body = "" };
        var refused = await Assert.ThrowsAsync<OutboundCallException>(() => CallsFor(veloquix).StartAsync(CallFrom(Spec["calls"][0])));

        Assert.Equal(401, refused.Status);
        Assert.Equal(2, veloquix.Calls.Count);
    }

    [Fact]
    public async Task NoTokenIssued_SaysWhy()
    {
        var veloquix = new Veloquix { TokenStatus = 400, TokenBody = "{\"error\":\"invalid_client\",\"error_description\":\"Unknown client.\"}" };
        var refused = await Assert.ThrowsAsync<OutboundCallException>(() => CallsFor(veloquix).StartAsync(CallFrom(Spec["calls"][0])));

        Assert.Contains("Unknown client.", refused.Message);
        Assert.Empty(veloquix.Calls);
    }

    [Fact]
    public void WhatIsMissing_IsSaidBeforeAnythingIsSent()
    {
        Assert.Throws<OutboundCallException>(() => new OutboundCalls(new OutboundCallsOptions { ClientId = "a", ClientSecret = "b" }));
        Assert.Throws<OutboundCallException>(() => new OutboundCalls(new OutboundCallsOptions { AccountId = "7", ApplicationId = "x" }));
    }

    [Fact]
    public async Task ACallWithoutBothNumbers_IsNeverSent()
    {
        var veloquix = new Veloquix();
        await Assert.ThrowsAsync<OutboundCallException>(() => CallsFor(veloquix).StartAsync(new OutboundCall { To = "+12145550100" }));

        Assert.Empty(veloquix.Calls);
        Assert.Empty(veloquix.TokenRequests);
    }

    /// <summary>Stands in for Veloquix: issues numbered tokens and answers the call route with what the test set.</summary>
    private sealed class Veloquix : HttpMessageHandler
    {
        public int Status { get; set; } = 202;
        public string Body { get; set; } = (string)Spec["answers"][0]["body"];
        public int TokenStatus { get; set; } = 200;
        public string TokenBody { get; set; }
        public bool RefuseFirstToken { get; set; }
        public List<(string Url, string Authorization, string Body)> Calls { get; } = [];
        public List<(string Url, string Body)> TokenRequests { get; } = [];

        protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
        {
            var body = request.Content == null ? "" : await request.Content.ReadAsStringAsync(cancellationToken);
            var url = request.RequestUri.ToString();
            if (url.StartsWith(Authority, StringComparison.Ordinal))
            {
                TokenRequests.Add((url, body));
                return Answer(TokenStatus, TokenBody ?? $"{{\"access_token\":\"token-{TokenRequests.Count}\",\"expires_in\":3600}}");
            }

            Calls.Add((url, request.Headers.Authorization?.ToString(), body));
            if (RefuseFirstToken && Calls.Count == 1) return Answer(401, "");
            return Answer(Status, Body);
        }

        private static HttpResponseMessage Answer(int status, string body)
            => new((HttpStatusCode)status) { Content = new StringContent(body, Encoding.UTF8) };
    }
}

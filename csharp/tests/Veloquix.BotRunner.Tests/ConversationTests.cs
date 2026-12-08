using System;
using System.Text.Json.Nodes;
using System.Threading;
using System.Threading.Tasks;
using Veloquix.BotRunner.Actions;
using Veloquix.BotRunner.Events;
using Xunit;

namespace Veloquix.BotRunner.Tests;

public class ConversationTests
{
    private static Conversation Chat() => Conversation.FromJson(Fixtures.Read("requests/chat-answer.json"));
    private static Conversation Call() => Conversation.FromJson(Fixtures.Read("requests/call-received.json"));

    private sealed record Order(int Id, string[] Items);

    [Fact]
    public void NothingChanged_SendsNoUpdates()
    {
        var response = JsonNode.Parse(Chat().ToResponseJson());

        Assert.Empty(response["actions"].AsArray());
        Assert.Empty(response["dataUpdates"].AsArray());
    }

    [Fact]
    public void Variables_ReadAndConvert()
    {
        var variables = Chat().Variables;

        Assert.Equal("gold", variables["customer.tier"]);
        Assert.Null(variables["missing"]);
        Assert.Equal("fallback", variables.Get("missing", "fallback"));
        Assert.Equal(2, variables.Get<int>("FailureCount"));
        Assert.True(variables.Get<bool>("user.verified"));
        Assert.Equal(0, variables.Get<int>("missing"));
        Assert.False(variables.TryGet<int>("customer.tier", out _));
        Assert.True(variables.Contains("pin"));
        Assert.Contains("order", variables.Names);

        var order = variables.Get<Order>("order");
        Assert.Equal(42, order.Id);
        Assert.Equal(["tea", "cups"], order.Items);
    }

    [Fact]
    public void Variables_WriteAndRoundTrip()
    {
        var variables = Chat().Variables;

        variables.Set("order", new Order(7, ["mug"]));
        variables.Set("ratio", 1.5);
        variables.Set("flag", true);
        variables["pin"] = "9999";
        variables["customer.tier"] = null;

        Assert.Equal(7, variables.Get<Order>("order").Id);
        Assert.Equal("1.5", variables["ratio"]);
        Assert.Equal("true", variables["flag"]);
        Assert.True(variables.IsSensitive("pin"));
        Assert.False(variables.Contains("customer.tier"));
    }

    [Fact]
    public void SettingTheSameValue_IsNotAChange()
    {
        var conversation = Chat();
        conversation.Variables["customer.tier"] = "gold";
        conversation.Tags.Add("vip");

        Assert.Empty(JsonNode.Parse(conversation.ToResponseJson())["dataUpdates"].AsArray());
    }

    [Fact]
    public void Language_DefaultsAndValidates()
    {
        var conversation = Call();

        Assert.Equal("en-US", conversation.Language);
        conversation.Language = Languages.Spanish.Mexico;
        Assert.Equal("es-MX", conversation.Variables["CurrentLanguage"]);
        Assert.Throws<BotRunnerException>(() => conversation.Language = " ");
    }

    [Fact]
    public void Settings_ClearWhenUnset()
    {
        var conversation = Chat();
        conversation.ParkingMinutes = 20;
        conversation.ParkingMinutes = null;
        conversation.TimeZone = "  ";

        Assert.Null(conversation.ParkingMinutes);
        Assert.Null(conversation.TimeZone);
        Assert.False(conversation.Variables.Contains("ParkingMinutes"));
    }

    [Fact]
    public void ExpectContacts_AppendsWithoutDuplicates()
    {
        var conversation = Chat();
        conversation.ExpectContacts("+15551230001", " Dana@Example.test ", "dana@example.test", "");

        Assert.Equal("+15551230001,Dana@Example.test", conversation.Variables["ExpectedContacts"]);
    }

    [Fact]
    public void Text_ReadsTheCatalogInTheConversationLanguage()
    {
        var messages = new MessageCatalog()
            .Add("greeting", "en-US", "Hello")
            .Add("greeting", "es-MX", "Hola");
        var conversation = Conversation.FromJson(Fixtures.Read("requests/chat-answer.json"), messages: messages);

        Assert.Equal("Hola", conversation.Text("greeting"));
        Assert.Throws<BotRunnerException>(() => conversation.Text("farewell"));
    }

    [Fact]
    public void Ask_OnAChannelThatIsNotOpen_Throws()
    {
        Assert.Throws<BotRunnerException>(() => Call().Ask("q", "Hi?", channel: ChannelType.Chat));
        Assert.Throws<BotRunnerException>(() => Chat().Ask("q", "Hi?", channel: ChannelType.Phone));
        Chat().Ask("q", "Hi?", channel: ChannelType.Sms);
    }

    [Fact]
    public void IncompleteActions_AreRejected()
    {
        var conversation = Call();
        conversation.Add(new LlmChat { Name = "chat" });

        var error = Assert.Throws<BotRunnerException>(conversation.ToResponseJson);
        Assert.Contains("chat", error.Message);
    }

    [Fact]
    public void Placeholders_UseBotRunnerSyntax()
    {
        Assert.Equal("$V{name}", Placeholder.Variable("name"));
        Assert.Equal("$S{crm-key}", Placeholder.Secret("crm-key"));
    }

    [Fact]
    public async Task Router_PicksEventThenStartThenActionThenFallback()
    {
        string hit = null;
        Task Mark(string name)
        {
            hit = name;
            return Task.CompletedTask;
        }

        var router = new BotRouter()
            .OnEvent<ConversationEnded>((_, _) => Mark("ended"))
            .OnStart((_, _) => Mark("start"))
            .On("ask-name", (_, _) => Mark("name"))
            .Otherwise((_, _) => Mark("fallback"));

        await router.HandleAsync(Call(), CancellationToken.None);
        Assert.Equal("start", hit);

        await router.HandleAsync(Chat(), CancellationToken.None);
        Assert.Equal("name", hit);

        await router.HandleAsync(Conversation.FromJson(Fixtures.Read("requests/ready.json")), CancellationToken.None);
        Assert.Equal("fallback", hit);

        var ended = "{\"conversationId\":\"00000000-0000-0000-0000-000000000001\",\"lastAction\":\"ask-name\",\"state\":{\"type\":\"ConversationEnded\",\"byUser\":true}}";
        await router.HandleAsync(Conversation.FromJson(ended), CancellationToken.None);
        Assert.Equal("ended", hit);
    }
}

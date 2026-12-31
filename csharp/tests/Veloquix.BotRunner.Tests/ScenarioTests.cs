using System;
using System.Collections.Generic;
using Veloquix.BotRunner.Actions;
using Veloquix.BotRunner.Events;
using Xunit;

namespace Veloquix.BotRunner.Tests;

/// <summary>
/// The same three scenarios are implemented in every language's SDK and must produce the same response
/// JSON, which is what keeps the SDKs wire-compatible with each other.
/// </summary>
public class ScenarioTests
{
    private static readonly Guid Secondary = Guid.Parse("00000000-0000-0000-0000-000000000003");

    [Fact]
    public void CallReceived_GreetsAndAsks()
    {
        var conversation = Conversation.FromJson(Fixtures.Read("requests/call-received.json"), "1001", "app-1");

        Assert.IsType<CallReceived>(conversation.Event);
        Assert.Null(conversation.LastAction);
        Assert.Equal(ChannelType.Phone, conversation.Channel);
        Assert.Equal("+15551230001", conversation.UserNumber);
        Assert.Equal("+15559870000", conversation.BotNumber);
        Assert.Equal("en-US", conversation.Language);
        Assert.True(conversation.SaveCustomerHistory);
        Assert.Equal("spring", ((CallReceived)conversation.Event).SIPHeaders["X-Campaign"]);

        conversation.Variables["greeted"] = "yes";
        conversation.Tags.Add("inbound");
        conversation.Say("greeting", "Thanks for calling Dr. Seda.", spokenMessage: "Thanks for calling Dr. say-duh.");
        conversation.Ask("ask-reason", "How can we help?")
            .AcceptMenu(new MenuOption("1", "appointment", "booking"), new MenuOption("2", "billing"))
            .AllowHelp()
            .AllowWait("Take your time.", "Are you still there?", maxMinutes: 2)
            .WithVoiceTimeouts(silence: TimeSpan.FromSeconds(6), pause: TimeSpan.FromMilliseconds(800));

        Fixtures.AssertMatches("responses/call-received.json", conversation.ToResponseJson());
    }

    [Fact]
    public void ChatAnswer_UpdatesVariablesAndTags()
    {
        var conversation = Conversation.FromJson(Fixtures.Read("requests/chat-answer.json"), "1001", "app-1");

        var answer = Assert.IsType<StringAnswerReceived>(conversation.Event);
        Assert.Equal("Dana", answer.Value);
        Assert.Equal("ask-name", answer.QuestionName);
        Assert.Equal("ask-name", conversation.LastAction);
        Assert.Equal(ChannelType.Chat, conversation.Channel);
        Assert.Equal("es-MX", conversation.Language);
        Assert.Equal(2, conversation.Failures);
        Assert.True(conversation.Variables.IsSensitive("pin"));
        Assert.True(conversation.Variables.IsSharedWithAgent("customer.tier"));
        Assert.True(conversation.Sender.IsVerified);
        Assert.Equal("Dana Reyes", conversation.Sender.Name);
        Assert.Equal("A-17", conversation.Sender.Attribute("accountId"));
        Assert.Equal("webchat", conversation.Sender.Channel);
        Assert.Equal("chat-123", conversation.Sender.Address);
        Assert.Equal("https://shop.example.test/help", conversation.Sender.PageUrl);
        Assert.Equal(2, conversation.Transcript.Count);
        Assert.Equal(Speaker.User, conversation.Transcript[1].Speaker);
        Assert.Equal("Dana Reyes", conversation.CustomerHistory.Customer.Name);
        Assert.Equal("Asked about a late order.", conversation.CustomerHistory.Conversations[0].Summary);
        Assert.Equal(["crm-key"], conversation.SecretNames);
        Assert.Equal(["prompts/support.json", "docs/returns.md"], conversation.Files);
        Assert.Equal(2, conversation.Tags.Count);

        conversation.Variables["name"] = answer.Value;
        conversation.Variables["customer.tier"] = "platinum";
        conversation.Variables.Set("card", "4111111111111111", sensitive: true);
        conversation.Variables.Set("visits", 3);
        conversation.Variables.Remove("scratch");
        conversation.Failures = 0;
        conversation.TimeZone = "America/Chicago";
        conversation.ParkConversation = true;
        conversation.ParkingMinutes = 30;
        conversation.CustomerHistoryDetails = "asked about order 42";
        conversation.ExpectContacts("+15551230001", "dana@example.test", "code:123456");
        conversation.Tags.Add("returning");
        conversation.Tags.Add("vip");
        conversation.Tags.Remove("billing");

        conversation.Say("thanks", $"Gracias, {Placeholder.Variable("name")}.");
        conversation.Ask("ask-topic", "¿En qué podemos ayudarte?")
            .ShowChoices(new Choice("order", "Mi pedido"), new Choice("other", "Otra cosa"))
            .AcceptNaturalLanguage(
                instructions: "Summarize what the customer wants in one sentence.",
                intents: [new NLPIntent("order", "Asking about an order"), new NLPIntent("other", "Anything else")],
                entities: [new NLPEntity("orderId", "The order number", "integer", required: true)])
            .WithChatTimeouts(silence: TimeSpan.Zero);

        Fixtures.AssertMatches("responses/chat-answer.json", conversation.ToResponseJson());
    }

    [Fact]
    public void Ready_EveryAction()
    {
        var conversation = Conversation.FromJson(Fixtures.Read("requests/ready.json"), "1001", "app-1");

        Assert.IsType<Ready>(conversation.Event);
        Assert.Equal(Secondary, conversation.Secondary.Id);
        Assert.True(conversation.Secondary.Channels.Phone.IsOutbound);

        byte[] audio = [0, 1, 2, 3, 250, 251, 252, 253];

        conversation.Say("say", "Hello.", channel: ChannelType.SMS, language: "fr-FR", voice: "voice-1", usesSSML: true, connectionId: Secondary);
        conversation.PlayAudio("play", audio, repeatCount: 2);
        conversation.SendDTMF("keys", "1#");
        conversation.SendSMS("text", "Your code is 1234.", toNumber: "+15550001111");
        conversation.Analyze("analyze", "I want to cancel", instructions: "Why are they calling?",
            intents: [new NLPIntent("cancel", "Wants to cancel")],
            entities: [new NLPEntity("reason") { AllowedValues = ["price", "moving"] }],
            sensitive: true);
        conversation.Add(new LLMChat
        {
            Name = "chat",
            ChatName = "booking",
            InitialMessage = "I need an appointment",
            MaxRounds = 8,
            Sensitive = true,
            AllowOmnichannel = true,
            Voice = "voice-2",
            Replacements = [new Replacement("Dr\\. Seda", "Dr. Seda")],
            SpokenReplacements = [new Replacement("Seda", "say-duh")],
            Prompt = new Prompt
            {
                Topic = "Book an appointment for the caller.",
                Role = "A friendly scheduler.",
                Documentation = "We are open 9 to 5 on weekdays.",
                MaxSeconds = 60,
                MaxTotalRounds = 10,
                MaxInteractiveRounds = 4,
                Tools =
                [
                    new RequestInput(),
                    new DocumentSearch { Name = "policies", Description = "Search office policies.", CollectionName = "policies", SearchTags = ["office"] },
                    new FunctionCall
                    {
                        Name = "findSlots",
                        Description = "Finds open appointment slots.",
                        Parameters = [new TypedField("day", "The day to search", "string")],
                        ResponseDescription = "The open slots.",
                        ResponseValues = [new TypedField("slots", "Comma-separated times")]
                    }
                ],
                Outcomes =
                [
                    ExpectedOutcome.Values("BOOKED", "Booked", "An appointment was booked.", new Field("day", "The day"), new Field("time", "The time")),
                    ExpectedOutcome.Text("MESSAGE", "Message", "The caller left a message.", "The message, word for word."),
                    ExpectedOutcome.JSON("TICKET", "Ticket", "A ticket is needed.", new TypedField("priority", "low or high")),
                    ExpectedOutcome.JSON("RAW", "Raw", "Raw JSON.", "{\"type\":\"object\"}")
                ],
                Properties = [new Field("callerName", "Dana")]
            }
        });
        conversation.Add(new LLMOnePass
        {
            Name = "one-pass",
            Input = "Tuesday at 3",
            Prompt = new PromptFile("prompts/support.json") { Documentation = new DocumentationFile("docs/returns.md") }
        });
        conversation.AnswerToolCalls("tool-results", "booking",
            new ToolResult("findSlots", new Dictionary<string, string> { ["slots"] = "15:00,16:00" }),
            ToolResult.Failed("lookup", "not found"));
        conversation.Listen("listen", ["agent", "representative"], stopOnTrigger: true, interruptCurrentStep: false);
        conversation.Add(new BackgroundListener { Name = "listen-key", Triggers = [new KeyTrigger("zero", "0")] });
        conversation.StopListening("stop-listening", "listen");
        conversation.Dial("dial", "+15554440002", timeoutSeconds: 20, presentCallerNumber: true, detectAnsweringMachine: false);
        conversation.DialSkill("dial-skill", "reception", timeoutSeconds: 25, useQueue: true);
        conversation.ConnectCallToSkill("connect-call", "sales");
        conversation.ConnectCall("connect-call-agent", ConnectCall.Agent(Guid.Parse("00000000-0000-0000-0000-000000000080")),
            politeHangup: "Sorry, the caller hung up.", timeoutSeconds: 20);
        conversation.ConnectCall("connect-call-location", ConnectCall.Location(Guid.Parse("00000000-0000-0000-0000-000000000081")));
        conversation.Add(new OutboundDial { Name = "call-out", To = "+15551230001", From = "+15559870000", TimeoutSeconds = 15 });
        conversation.Connect("connect", CloseStrategy.KeepAliveForUser);
        conversation.ConnectWithTranslation("connect-translated", "es-MX");
        conversation.Add(new CloseConnection { Name = "close-agent", ConnectionId = Secondary });
        conversation.Add(new CloseChannel { Name = "close-sms", Channel = ChannelType.SMS });
        conversation.Add(new ClearAudio { Name = "clear" });
        conversation.Add(new EnterQueue
        {
            Name = "queue",
            QueueId = Guid.Parse("00000000-0000-0000-0000-000000000080"),
            UpdateEverySeconds = 30,
            OfferCallback = true,
            CloseStrategy = CloseStrategy.KeepAlive,
            CallbackPrompts = new CallbackPrompts { Offer = "Want a callback in {minutes} minutes?" }
        });
        conversation.LeaveQueue("leave-queue");
        conversation.RequestCallback("callback", "+15551230001");
        conversation.TransferToBot("transfer", Guid.Parse("00000000-0000-0000-0000-000000000061"), "billing question", timeoutSeconds: 10);
        conversation.RecordMessage("voicemail", Guid.Parse("00000000-0000-0000-0000-000000000099"), maxSeconds: 90);
        conversation.AskWithAudio("ask-audio", audio, repeatCount: 1)
            .AcceptNumber(minLength: 4, maxLength: 6, allowDecimal: true, pattern: "^\\d+$", finishKey: "#", mode: InputMode.Keypad)
            .AcceptText(minLength: 1, maxLength: 50, mode: InputMode.Voice)
            .AcceptYesNo()
            .AllowDontKnow()
            .ShowYesNoButtons("Sí", "No")
            .ShowDatePicker(new DateOnly(2026, 1, 1), new DateOnly(2026, 12, 31))
            .ShowTimePicker(new TimeOnly(9, 0), new TimeOnly(17, 30), stepSeconds: 900)
            .ShowEmailField()
            .ShowPhoneNumberField()
            .ShowCallIn("+15559870000", "Keep this chat open.")
            .WithSMSTimeouts(silence: TimeSpan.FromSeconds(120), pause: TimeSpan.FromSeconds(5));
        conversation.End("goodbye");

        Fixtures.AssertMatches("responses/ready.json", conversation.ToResponseJson());
    }
}

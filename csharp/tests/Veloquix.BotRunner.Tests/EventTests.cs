using System;
using System.Linq;
using System.Text.Json;
using Veloquix.BotRunner.Events;
using Veloquix.BotRunner.Internal;
using Xunit;

namespace Veloquix.BotRunner.Tests;

public class EventTests
{
    private static readonly BotEvent[] Events = JsonSerializer.Deserialize<BotEvent[]>(Fixtures.Read("events.json"), Json.Wire);

    private static T Single<T>() where T : BotEvent => Events.OfType<T>().First();

    [Fact]
    public void EveryKnownEventIsRecognized()
    {
        var unknown = Events.OfType<UnknownEvent>().ToList();

        Assert.Equal(49, Events.Length);
        Assert.Single(unknown);
        Assert.All(Events, e => Assert.False(string.IsNullOrEmpty(e.Type)));
    }

    [Fact]
    public void UnknownEventKeepsWhatItCan()
    {
        var unknown = Single<UnknownEvent>();

        Assert.Equal("SomethingFromTheFuture", unknown.Type);
        Assert.Equal(ChannelType.Chat, unknown.Channel);
        Assert.Equal(Guid.Parse("00000000-0000-0000-0000-000000000002"), unknown.ConnectionId);
        Assert.True(unknown.Raw.GetProperty("shiny").GetBoolean());
    }

    [Fact]
    public void AnswersCarryTheirValues()
    {
        var number = Single<NumericAnswerReceived>();
        Assert.Equal(42.5m, number.Value);
        Assert.True(number.UsedKeypad);
        Assert.Equal([ValidationFailure.AboveMaxLength], number.ValidationFailures);
        Assert.Equal("q", number.QuestionName);
        Assert.Equal(ChannelType.Phone, number.Channel);
        Assert.Equal(new DateTimeOffset(2026, 6, 15, 14, 5, 0, TimeSpan.Zero), number.Timestamp);

        Assert.Equal("hello", Single<StringAnswerReceived>().Value);
        Assert.True(Single<YesNoAnswerReceived>().Value);
        Assert.Equal("2", Single<DTMFAnswerReceived>().Key);
        Assert.Equal(InvalidReason.Silence, Single<InvalidAnswerReceived>().Reason);

        var nlp = Single<NLPAnswerReceived>();
        Assert.Equal("wants to cancel", nlp.Reply);
        Assert.Equal("cancel", nlp.Intent);
        Assert.Equal("42", nlp.Entities["orderId"]);
        Assert.Equal("medium", nlp.Confidence.Answer);
    }

    [Fact]
    public void ConversationEventsCarryTheirDetails()
    {
        var call = Single<CallReceived>();
        Assert.True(call.MayBeJunk);
        Assert.Equal("1", call.SIPHeaders["X-A"]);
        Assert.Equal("billing question", call.TransferredFrom.Reason);

        Assert.Equal(Answerer.Human, Single<OutboundCallStarted>().Answerer);
        Assert.Equal("hi", Single<SMSReceived>().Text);
        Assert.Equal(ChannelType.SMS, Single<ChannelClosed>().Channel);
        Assert.Equal(30, Single<Stalled>().MaxIdleSeconds);
        Assert.Equal(MissedReason.Closed, Single<ConnectionMissed>().Reason);
        Assert.Equal(Answerer.NotChecked, Single<ConnectionMade>().Answerer);
        Assert.Equal(ConnectCallOutcome.Connected, Single<ConnectCallFinished>().Outcome);
        Assert.Equal(Guid.Parse("00000000-0000-0000-0000-000000000003"), Single<ConnectCallFinished>().ConnectionId);
        Assert.Equal("supervisor", Single<ListenerTriggered>().Keyword);
        Assert.Equal("hello", Single<UtteranceTranslated>().Translation);
        Assert.Equal(23, Single<MessageRecorded>().Seconds);

        var ended = Single<ConversationEnded>();
        Assert.True(ended.ByUser);
        Assert.Equal(new DateTimeOffset(2026, 6, 15, 14, 30, 0, TimeSpan.Zero), ended.ParkedUntil);
        Assert.Equal(Guid.Parse("00000000-0000-0000-0000-000000000061"), ended.TransferredTo);
    }

    [Fact]
    public void QueueEventsCarryTheirDetails()
    {
        var entered = Single<QueueEntered>();
        Assert.Equal(3, entered.Position);
        Assert.Equal(240, entered.EstimatedWaitSeconds);
        Assert.True(entered.CallbackOffered);

        Assert.Equal(QueueCallbackRefusal.InvalidNumber, Single<QueueCallbackRefused>().Reason);
        Assert.Equal(QueueLeftReason.QueueFull, Single<QueueLeft>().Reason);
        Assert.True(Single<QueueCallbackScheduled>().OfferedByBotRunner);
        Assert.Equal(2, Single<QueueCallbackAnswered>().Attempt);
        Assert.Equal(Guid.Parse("00000000-0000-0000-0000-000000000090"), Single<QueueConnected>().AgentId);
    }

    [Fact]
    public void LLMOutcomesAreFlattened()
    {
        var outcomes = Events.OfType<LLMComplete>().Select(e => e.Outcome).ToList();

        Assert.Equal("BOOKED", outcomes[0].Code);
        Assert.Equal("Tuesday", outcomes[0].Values["day"]);
        Assert.Equal("15:00", outcomes[0].Values["time"]);
        Assert.False(outcomes[0].IsFailure);

        Assert.True(outcomes[1].IsFailure);
        Assert.Equal("timed out", outcomes[1].Text);

        Assert.Equal("{\"priority\":\"high\"}", outcomes[2].JSON);
        Assert.Equal("DONE", outcomes[3].Code);
        Assert.Empty(outcomes[3].Values);

        var first = Events.OfType<LLMComplete>().First();
        Assert.Equal(Speaker.LLM, first.Transcript[0].Speaker);
        Assert.Equal("booking", first.Transcript[0].Chat);

        var calls = Single<LLMToolCalls>();
        Assert.Equal("findSlots", calls.Calls[0].Name);
        Assert.Equal("Tuesday", calls.Calls[0].Parameters["day"]);

        Assert.Equal("billing", Single<NLPAnalysisComplete>().Reply);
    }

    [Fact]
    public void UnknownEnumValuesDoNotBreakParsing()
    {
        var missed = JsonSerializer.Deserialize<BotEvent>("{\"type\":\"ConnectionMissed\",\"reason\":\"SolarFlare\"}", Json.Wire);

        Assert.Equal(MissedReason.Unknown, Assert.IsType<ConnectionMissed>(missed).Reason);
    }

    [Fact]
    public void AConnectCallOutcomeThisSDKDoesNotKnowIsNeverReadAsConnected()
    {
        var finished = JsonSerializer.Deserialize<BotEvent>("{\"type\":\"ConnectCallFinished\",\"outcome\":\"SolarFlare\"}", Json.Wire);

        Assert.Equal(ConnectCallOutcome.Unknown, Assert.IsType<ConnectCallFinished>(finished).Outcome);
        Assert.Equal(Guid.Empty, finished.ConnectionId);
    }
}

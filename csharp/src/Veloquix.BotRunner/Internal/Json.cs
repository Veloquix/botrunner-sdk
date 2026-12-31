using System;
using System.Collections.Generic;
using System.Reflection;
using System.Text.Json;
using System.Text.Json.Serialization;
using Veloquix.BotRunner.Events;

namespace Veloquix.BotRunner.Internal;

/// <summary>The JSON settings for talking to BotRunner and for storing values in variables.</summary>
internal static class Json
{
    public static readonly JsonSerializerOptions Wire = new()
    {
        PropertyNamingPolicy = JsonNamingPolicy.CamelCase,
        PropertyNameCaseInsensitive = true,
        DefaultIgnoreCondition = JsonIgnoreCondition.WhenWritingNull,
        Converters = { new LenientEnumConverterFactory(), new BotEventConverter() }
    };

    public static readonly JsonSerializerOptions Variables = new(JsonSerializerDefaults.Web)
    {
        Converters = { new JsonStringEnumConverter() }
    };
}

/// <summary>
/// Reads the event BotRunner sent into its concrete type. A type this SDK does not know becomes an
/// <see cref="UnknownEvent"/> so that a newer BotRunner never breaks an older bot.
/// </summary>
internal sealed class BotEventConverter : JsonConverter<BotEvent>
{
    private static readonly Dictionary<string, Type> Types = new(StringComparer.OrdinalIgnoreCase)
    {
        ["NumericAnswerReceived"] = typeof(NumericAnswerReceived),
        ["StringAnswerReceived"] = typeof(StringAnswerReceived),
        ["YesNoAnswerReceived"] = typeof(YesNoAnswerReceived),
        ["DTMFAnswerReceived"] = typeof(DTMFAnswerReceived),
        ["NLPAnswerReceived"] = typeof(NLPAnswerReceived),
        ["UserNeedsTime"] = typeof(UserNeedsTime),
        ["UserIsReady"] = typeof(UserIsReady),
        ["UserWantsHelp"] = typeof(UserWantsHelp),
        ["UserDoesntKnow"] = typeof(UserDoesntKnow),
        ["InvalidAnswerReceived"] = typeof(InvalidAnswerReceived),
        ["CallReceived"] = typeof(CallReceived),
        ["OutboundCallStarted"] = typeof(OutboundCallStarted),
        ["SMSReceived"] = typeof(SMSReceived),
        ["MessageReceived"] = typeof(MessageReceived),
        ["Ready"] = typeof(Ready),
        ["Stalled"] = typeof(Stalled),
        ["NoAudioDetected"] = typeof(NoAudioDetected),
        ["SystemFailure"] = typeof(SystemFailure),
        ["ChannelClosed"] = typeof(ChannelClosed),
        ["ConversationEnded"] = typeof(ConversationEnded),
        ["ConversationAbandoned"] = typeof(ConversationAbandoned),
        ["ConversationResumed"] = typeof(ConversationResumed),
        ["UserDisconnected"] = typeof(UserDisconnected),
        ["UserReconnected"] = typeof(UserReconnected),
        ["MessageRecorded"] = typeof(MessageRecorded),
        ["ConnectionMissed"] = typeof(ConnectionMissed),
        ["ConnectionMade"] = typeof(ConnectionMade),
        ["ConnectionClosed"] = typeof(ConnectionClosed),
        ["ConnectionsJoined"] = typeof(ConnectionsJoined),
        ["ConnectCallFinished"] = typeof(ConnectCallFinished),
        ["TransferStarted"] = typeof(TransferStarted),
        ["ListenerTriggered"] = typeof(ListenerTriggered),
        ["ListenerStopped"] = typeof(ListenerStopped),
        ["UtteranceTranslated"] = typeof(UtteranceTranslated),
        ["TranslationStopped"] = typeof(TranslationStopped),
        ["QueueEntered"] = typeof(QueueEntered),
        ["QueueUpdate"] = typeof(QueueUpdate),
        ["QueueCallbackScheduled"] = typeof(QueueCallbackScheduled),
        ["QueueCallbackRefused"] = typeof(QueueCallbackRefused),
        ["QueueCallbackAnswered"] = typeof(QueueCallbackAnswered),
        ["QueueConnected"] = typeof(QueueConnected),
        ["QueueLeft"] = typeof(QueueLeft),
        ["LLMComplete"] = typeof(LLMComplete),
        ["LLMToolCalls"] = typeof(LLMToolCalls),
        ["NLPAnalysisComplete"] = typeof(NLPAnalysisComplete)
    };

    public override bool CanConvert(Type typeToConvert) => typeToConvert == typeof(BotEvent);

    public override BotEvent Read(ref Utf8JsonReader reader, Type typeToConvert, JsonSerializerOptions options)
    {
        using var document = JsonDocument.ParseValue(ref reader);
        var root = document.RootElement;
        if (root.ValueKind != JsonValueKind.Object)
        {
            return null;
        }

        string name = null;
        foreach (var property in root.EnumerateObject())
        {
            if (string.Equals(property.Name, "type", StringComparison.OrdinalIgnoreCase) && property.Value.ValueKind == JsonValueKind.String)
            {
                name = property.Value.GetString();
                break;
            }
        }

        if (name != null && Types.TryGetValue(name, out var type))
        {
            return (BotEvent)root.Deserialize(type, options);
        }

        var unknown = root.Deserialize<UnknownEvent>(options);
        unknown.Raw = root.Clone();
        return unknown;
    }

    public override void Write(Utf8JsonWriter writer, BotEvent value, JsonSerializerOptions options)
        => JsonSerializer.Serialize(writer, value, value.GetType(), options);
}

/// <summary>
/// Writes enums by name and reads them without regard to case. A name this SDK does not know becomes
/// the enum's <c>Unknown</c> member (or its first member) instead of an error.
/// </summary>
internal sealed class LenientEnumConverterFactory : JsonConverterFactory
{
    public override bool CanConvert(Type typeToConvert) => typeToConvert.IsEnum;

    public override JsonConverter CreateConverter(Type typeToConvert, JsonSerializerOptions options)
        => (JsonConverter)Activator.CreateInstance(typeof(LenientEnumConverter<>).MakeGenericType(typeToConvert));
}

internal sealed class LenientEnumConverter<T> : JsonConverter<T> where T : struct, Enum
{
    private static readonly Dictionary<string, T> ByName = new(StringComparer.OrdinalIgnoreCase);
    private static readonly Dictionary<T, string> Names = [];
    private static readonly T Fallback;

    static LenientEnumConverter()
    {
        foreach (var field in typeof(T).GetFields(BindingFlags.Public | BindingFlags.Static))
        {
            var value = (T)field.GetValue(null);
            var name = field.GetCustomAttribute<JsonStringEnumMemberNameAttribute>()?.Name ?? field.Name;
            ByName[name] = value;
            ByName.TryAdd(field.Name, value);
            Names[value] = name;
        }

        Fallback = ByName.GetValueOrDefault("Unknown");
    }

    public override T Read(ref Utf8JsonReader reader, Type typeToConvert, JsonSerializerOptions options)
    {
        if (reader.TokenType == JsonTokenType.String)
        {
            return ByName.GetValueOrDefault(reader.GetString() ?? string.Empty, Fallback);
        }

        if (reader.TokenType == JsonTokenType.Number && reader.TryGetInt32(out var number))
        {
            var value = (T)Enum.ToObject(typeof(T), number);
            return Names.ContainsKey(value) ? value : Fallback;
        }

        reader.Skip();
        return Fallback;
    }

    public override void Write(Utf8JsonWriter writer, T value, JsonSerializerOptions options)
        => writer.WriteStringValue(Names.GetValueOrDefault(value) ?? value.ToString());
}

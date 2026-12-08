using System;
using System.Collections.Generic;
using System.Linq;
using System.Text.Json.Serialization;
using Veloquix.BotRunner.Internal;

namespace Veloquix.BotRunner.Actions;

/// <summary>
/// Asks the person something and waits for an answer. Chain the <c>Accept…</c> and <c>Show…</c> methods
/// to say what a valid answer looks like; the answer arrives as the next event. Only one question can be
/// open at a time, so make it the last action of the turn.
/// </summary>
public abstract class Question : ConnectionAction
{
    /// <summary>Defaults to the conversation's language.</summary>
    public string LanguageCode { get; set; }
    /// <summary>Defaults to the channel the conversation is happening on.</summary>
    public ChannelType ChannelType { get; set; }
    [JsonPropertyName("voiceChannelOverrides")]
    public VoiceTimeouts VoiceTimeouts { get; set; }
    [JsonPropertyName("smsChannelOverrides")]
    public TextTimeouts SmsTimeouts { get; set; }
    [JsonPropertyName("chatChannelOverrides")]
    public TextTimeouts ChatTimeouts { get; set; }
    /// <summary>Whether the question is kept in the transcript.</summary>
    [JsonPropertyName("canRecord")]
    public bool RecordQuestion { get; set; } = true;
    /// <summary>Whether the answer is kept in the transcript.</summary>
    [JsonPropertyName("canRecordResponse")]
    public bool RecordAnswer { get; set; } = true;
    /// <summary>Treat what was heard so far as the answer if the caller hangs up mid-answer.</summary>
    public bool ProcessOnHangup { get; set; }
    /// <summary>Whether the person can start answering before the question has finished playing.</summary>
    public bool AllowInterruption { get; set; } = true;
    /// <summary>Whether the person may answer on a different channel than the one the question was asked on.</summary>
    public bool AllowOmnichannel { get; set; }
    public List<AllowedInput> AllowedInputs { get; set; } = [];

    /// <summary>Accepts a number, spoken or keyed. Lengths count digits.</summary>
    public Question AcceptNumber(int? minLength = null, int? maxLength = null, bool allowDecimal = false,
        string pattern = null, string finishKey = null, InputMode mode = InputMode.Both)
        => With(new NumericInput
        {
            MinLength = minLength, MaxLength = maxLength, AllowDecimal = allowDecimal,
            Pattern = pattern, FinishKey = finishKey, Mode = mode
        });

    /// <summary>Accepts free text, optionally limited by length or a regular expression.</summary>
    public Question AcceptText(int? minLength = null, int? maxLength = null, string pattern = null,
        string finishKey = null, InputMode mode = InputMode.Both)
        => With(new StringInput
        {
            MinLength = minLength, MaxLength = maxLength, Pattern = pattern, FinishKey = finishKey, Mode = mode
        });

    /// <summary>Accepts a yes or a no.</summary>
    public Question AcceptYesNo(InputMode mode = InputMode.Both)
        => With(new YesNoInput { Mode = mode });

    /// <summary>Accepts one option from a menu; each option is a phone key plus the words that also select it.</summary>
    public Question AcceptMenu(params MenuOption[] options)
        => With(new DtmfInput { Options = options.ToList() });

    /// <summary>
    /// Has the answer interpreted for you: give instructions to follow, intents to choose between,
    /// entities to extract, or any mix. Arrives as an NlpAnswerReceived event.
    /// </summary>
    public Question AcceptNaturalLanguage(string instructions = null, IEnumerable<NlpIntent> intents = null,
        IEnumerable<NlpEntity> entities = null)
        => With(new NlpInput
        {
            Instructions = instructions, Intents = intents?.ToList() ?? [], Entities = entities?.ToList() ?? []
        });

    /// <summary>Lets the person ask for help; arrives as a UserWantsHelp event.</summary>
    public Question AllowHelp() => Other(o => o.AllowHelp = true);

    /// <summary>Lets the person say they do not know; arrives as a UserDoesntKnow event.</summary>
    public Question AllowDontKnow() => Other(o => o.AllowDontKnow = true);

    /// <summary>
    /// Lets the person ask for a moment. BotRunner says <paramref name="onWaitMessage"/>, waits up to
    /// <paramref name="maxMinutes"/>, then says <paramref name="onWaitEndedMessage"/>.
    /// </summary>
    public Question AllowWait(string onWaitMessage, string onWaitEndedMessage, int maxMinutes = 3)
        => Other(o =>
        {
            o.AllowWait = true;
            o.OnWaitMessage = onWaitMessage;
            o.OnWaitEndedMessage = onWaitEndedMessage;
            o.MaxWaitInMinutes = maxMinutes;
        });

    /// <summary>Web chat: shows yes and no buttons.</summary>
    public Question ShowYesNoButtons(string yesLabel = "Yes", string noLabel = "No")
        => With(new WebchatYesNoInput { YesLabel = yesLabel, NoLabel = noLabel });

    /// <summary>Web chat: shows a list of choices; the answer's value is the chosen option's value.</summary>
    public Question ShowChoices(params Choice[] choices)
        => With(new WebchatSelectionInput { Options = choices.ToList() });

    /// <summary>Web chat: shows a date picker.</summary>
    public Question ShowDatePicker(DateOnly? minimum = null, DateOnly? maximum = null)
        => With(new WebchatDateInput { Minimum = minimum, Maximum = maximum });

    /// <summary>Web chat: shows a time picker.</summary>
    public Question ShowTimePicker(TimeOnly? minimum = null, TimeOnly? maximum = null, int stepSeconds = 60)
        => With(new WebchatTimeInput { Minimum = minimum, Maximum = maximum, StepSeconds = stepSeconds });

    /// <summary>Web chat: shows an email field.</summary>
    public Question ShowEmailField() => With(new WebchatEmailInput());

    /// <summary>Web chat: shows a phone number field.</summary>
    public Question ShowPhoneNumberField() => With(new WebchatPhoneNumberInput());

    /// <summary>
    /// Web chat: asks the person to phone in and keeps the chat open while they do. Pair it with
    /// <see cref="Conversation.ExpectContacts"/> so their call joins this conversation.
    /// </summary>
    public Question ShowCallIn(string numberToCall = null, string instructions = null)
        => With(new WebchatCallInInput { NumberToCall = numberToCall, Instructions = instructions });

    /// <summary>Adds an input you built yourself.</summary>
    public Question With(AllowedInput input)
    {
        AllowedInputs.Add(input);
        return this;
    }

    /// <summary>
    /// Phone: how long to wait in silence before giving up on an answer, and how long a pause ends one.
    /// Null keeps the default.
    /// </summary>
    public Question WithVoiceTimeouts(TimeSpan? silence = null, TimeSpan? pause = null)
    {
        VoiceTimeouts = new VoiceTimeouts
        {
            SilenceMilliseconds = (int?)silence?.TotalMilliseconds, PauseMilliseconds = (int?)pause?.TotalMilliseconds
        };
        return this;
    }

    /// <summary>
    /// Web chat: how long to wait for an answer (zero waits forever) and how long to keep collecting
    /// follow-up messages as one answer. Null keeps the default.
    /// </summary>
    public Question WithChatTimeouts(TimeSpan? silence = null, TimeSpan? pause = null)
    {
        ChatTimeouts = new TextTimeouts
        {
            SilenceSeconds = (int?)silence?.TotalSeconds, PauseSeconds = (int?)pause?.TotalSeconds
        };
        return this;
    }

    /// <summary>Text messages: the same as <see cref="WithChatTimeouts"/>.</summary>
    public Question WithSmsTimeouts(TimeSpan? silence = null, TimeSpan? pause = null)
    {
        SmsTimeouts = new TextTimeouts
        {
            SilenceSeconds = (int?)silence?.TotalSeconds, PauseSeconds = (int?)pause?.TotalSeconds
        };
        return this;
    }

    private Question Other(Action<OtherInputs> change)
    {
        var other = AllowedInputs.OfType<OtherInputs>().FirstOrDefault();
        if (other == null)
        {
            other = new OtherInputs();
            AllowedInputs.Add(other);
        }

        change(other);
        return this;
    }
}

/// <summary>A question asked in words.</summary>
public sealed class AskQuestion : Question
{
    /// <summary>The text shown in chat and recorded in the transcript.</summary>
    public string Message { get; set; }
    /// <summary>Optional phone-only wording, for pronunciation hints or SSML.</summary>
    public string SpokenMessage { get; set; }
    [JsonPropertyName("usesSSML")]
    public bool UsesSsml { get; set; }
    /// <summary>A specific speech voice; leave null for the default.</summary>
    public string Voice { get; set; }
    /// <summary>Set when the answer is expected to contain sensitive information.</summary>
    public bool Sensitive { get; set; }
}

/// <summary>A question asked by playing audio you supply: raw 16-bit, 8 kHz, mono PCM.</summary>
public sealed class AskAudio : Question
{
    public AudioOutput Output { get; set; }
}

/// <summary>The audio a question is asked with: raw 16-bit, 8 kHz, mono PCM.</summary>
[JsonPolymorphic(TypeDiscriminatorPropertyName = "type")]
[JsonDerivedType(typeof(AudioOutput), "AudioOutput")]
public class AudioOutput
{
    [JsonPropertyName("base64")]
    public byte[] Audio { get; set; }
    [JsonInclude]
    internal string Format { get; set; } = WellKnown.AudioFormat;
    /// <summary>How many extra times to play it after the first.</summary>
    public int RepeatCount { get; set; }
}

/// <summary>How long a phone question waits: in silence before giving up, and for a pause that ends the answer.</summary>
public sealed class VoiceTimeouts
{
    [JsonPropertyName("silenceTimeoutInMilliseconds")]
    public int? SilenceMilliseconds { get; set; }
    [JsonPropertyName("segmentationSilenceTimeoutInMilliseconds")]
    public int? PauseMilliseconds { get; set; }
}

/// <summary>How long a text or chat question waits: for an answer, and for follow-up messages to count as the same answer.</summary>
public sealed class TextTimeouts
{
    [JsonPropertyName("silenceTimeoutInSeconds")]
    public int? SilenceSeconds { get; set; }
    [JsonPropertyName("segmentationSilenceInSeconds")]
    public int? PauseSeconds { get; set; }
}

/// <summary>One kind of answer a question accepts.</summary>
[JsonPolymorphic(TypeDiscriminatorPropertyName = "type")]
[JsonDerivedType(typeof(NumericInput), "NumericInput")]
[JsonDerivedType(typeof(StringInput), "StringInput")]
[JsonDerivedType(typeof(YesNoInput), "YesNoInput")]
[JsonDerivedType(typeof(DtmfInput), "DTMFInput")]
[JsonDerivedType(typeof(OtherInputs), "OtherInputs")]
[JsonDerivedType(typeof(NlpInput), "NLPInput")]
[JsonDerivedType(typeof(WebchatYesNoInput), "WebchatYesNoInput")]
[JsonDerivedType(typeof(WebchatSelectionInput), "WebchatSelectionInput")]
[JsonDerivedType(typeof(WebchatDateInput), "WebchatDateInput")]
[JsonDerivedType(typeof(WebchatTimeInput), "WebchatTimeInput")]
[JsonDerivedType(typeof(WebchatEmailInput), "WebchatEmailInput")]
[JsonDerivedType(typeof(WebchatPhoneNumberInput), "WebchatPhoneNumberInput")]
[JsonDerivedType(typeof(WebchatCallInInput), "WebchatCallInInput")]
public abstract class AllowedInput;

/// <summary>Accepts a number.</summary>
public sealed class NumericInput : AllowedInput
{
    public int? MinLength { get; set; }
    public int? MaxLength { get; set; }
    public bool AllowDecimal { get; set; }
    /// <summary>A regular expression the answer must match.</summary>
    [JsonPropertyName("regexValidation")]
    public string Pattern { get; set; }
    /// <summary>The phone key that ends keyed entry, e.g. "#".</summary>
    [JsonPropertyName("finishDTMFKey")]
    public string FinishKey { get; set; }
    [JsonPropertyName("voiceAndDTMFUsage")]
    public InputMode Mode { get; set; }
}

/// <summary>Accepts free text.</summary>
public sealed class StringInput : AllowedInput
{
    public int? MinLength { get; set; }
    public int? MaxLength { get; set; }
    /// <summary>A regular expression the answer must match.</summary>
    [JsonPropertyName("regexValidation")]
    public string Pattern { get; set; }
    /// <summary>The phone key that ends keyed entry, e.g. "#".</summary>
    [JsonPropertyName("finishDTMFKey")]
    public string FinishKey { get; set; }
    [JsonPropertyName("voiceAndDTMFUsage")]
    public InputMode Mode { get; set; }
}

/// <summary>Accepts a yes or a no.</summary>
public sealed class YesNoInput : AllowedInput
{
    [JsonPropertyName("voiceAndDTMFUsage")]
    public InputMode Mode { get; set; }
}

/// <summary>Accepts one option from a menu, chosen by phone key or by saying one of its keywords.</summary>
public sealed class DtmfInput : AllowedInput
{
    [JsonPropertyName("allowedEntries")]
    public List<MenuOption> Options { get; set; } = [];
    [JsonPropertyName("voiceAndDTMFUsage")]
    public InputMode Mode { get; set; }
}

/// <summary>A menu option: the phone key that selects it and the spoken words that also do.</summary>
public sealed class MenuOption
{
    public MenuOption() { }

    public MenuOption(string key, params string[] keywords)
    {
        Key = key;
        Keywords = keywords.ToList();
    }

    public string Key { get; set; }
    public List<string> Keywords { get; set; } = [];
}

/// <summary>Accepts the side answers people give instead of answering: asking for help, not knowing, or needing a moment.</summary>
public sealed class OtherInputs : AllowedInput
{
    [JsonPropertyName("allowIDontKnow")]
    public bool AllowDontKnow { get; set; }
    public bool AllowHelp { get; set; }
    public bool AllowWait { get; set; }
    public int MaxWaitInMinutes { get; set; }
    public string OnWaitMessage { get; set; }
    public string OnWaitEndedMessage { get; set; }
}

/// <summary>Has the answer interpreted with natural-language understanding.</summary>
public sealed class NlpInput : AllowedInput
{
    public string Instructions { get; set; }
    public List<NlpIntent> Intents { get; set; } = [];
    public List<NlpEntity> Entities { get; set; } = [];
}

/// <summary>Web chat: yes and no buttons.</summary>
public sealed class WebchatYesNoInput : AllowedInput
{
    public string YesLabel { get; set; } = "Yes";
    public string NoLabel { get; set; } = "No";
}

/// <summary>Web chat: a list of choices.</summary>
public sealed class WebchatSelectionInput : AllowedInput
{
    public List<Choice> Options { get; set; } = [];
}

/// <summary>One choice in a web chat list: what the person sees and the value you get back.</summary>
public sealed class Choice
{
    public Choice() { }

    public Choice(string value, string label = null)
    {
        Value = value;
        Label = label ?? value;
    }

    public string Value { get; set; }
    public string Label { get; set; }
}

/// <summary>Web chat: a date picker.</summary>
public sealed class WebchatDateInput : AllowedInput
{
    public DateOnly? Minimum { get; set; }
    public DateOnly? Maximum { get; set; }
}

/// <summary>Web chat: a time picker.</summary>
public sealed class WebchatTimeInput : AllowedInput
{
    public TimeOnly? Minimum { get; set; }
    public TimeOnly? Maximum { get; set; }
    public int StepSeconds { get; set; } = 60;
}

/// <summary>Web chat: an email field.</summary>
public sealed class WebchatEmailInput : AllowedInput;

/// <summary>Web chat: a phone number field.</summary>
public sealed class WebchatPhoneNumberInput : AllowedInput;

/// <summary>Web chat: asks the person to phone in while the chat stays open.</summary>
public sealed class WebchatCallInInput : AllowedInput
{
    /// <summary>The number to call; null uses the bot's own voice line.</summary>
    public string NumberToCall { get; set; }
    /// <summary>Shown beside the number.</summary>
    public string Instructions { get; set; }
}

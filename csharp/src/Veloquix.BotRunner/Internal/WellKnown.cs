namespace Veloquix.BotRunner.Internal;

/// <summary>Variable names and constants BotRunner gives special meaning to.</summary>
internal static class WellKnown
{
    public const string DefaultLanguage = "en-US";
    public const string AudioFormat = "Raw16bit8kPCM";
    public const string LlmFailureCode = "FAILURE";

    public const string CurrentLanguage = "CurrentLanguage";
    public const string FailureCount = "FailureCount";
    public const string SaveCustomerHistory = "SaveCustomerHistory";
    public const string CustomerHistoryDetails = "CustomerHistoryDetails";
    public const string ParkConversation = "ParkConversation";
    public const string ParkingMinutes = "ParkingMinutes";
    public const string ExpectedContacts = "ExpectedContacts";
    public const string TimeZone = "TimeZone";

    public const string UserVerified = "user.verified";
    public const string UserId = "user.id";
    public const string UserName = "user.name";
    public const string UserEmail = "user.email";
    public const string UserPhone = "user.phone";
    public const string UserLocale = "user.locale";
    public const string UserAttributePrefix = "user.attr.";

    public const string SenderChannel = "omni.channel";
    public const string SenderAddress = "omni.from";
    public const string SenderSubject = "omni.subject";
    public const string SenderCode = "omni.code";
    public const string PageUrl = "omni.url";
    public const string PageSource = "omni.source";
    public const string PagePath = "omni.path";
}

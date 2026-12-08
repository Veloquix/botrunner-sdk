/** Variable names and constants BotRunner gives special meaning to. */
export const WellKnown = {
  defaultLanguage: "en-US",
  audioFormat: "Raw16bit8kPCM",
  llmFailureCode: "FAILURE",
  emptyId: "00000000-0000-0000-0000-000000000000",

  currentLanguage: "CurrentLanguage",
  failureCount: "FailureCount",
  saveCustomerHistory: "SaveCustomerHistory",
  customerHistoryDetails: "CustomerHistoryDetails",
  parkConversation: "ParkConversation",
  parkingMinutes: "ParkingMinutes",
  expectedContacts: "ExpectedContacts",
  timeZone: "TimeZone",

  userVerified: "user.verified",
  userId: "user.id",
  userName: "user.name",
  userEmail: "user.email",
  userPhone: "user.phone",
  userLocale: "user.locale",
  userAttributePrefix: "user.attr.",

  senderChannel: "omni.channel",
  senderAddress: "omni.from",
  senderSubject: "omni.subject",
  senderCode: "omni.code",
  pageUrl: "omni.url",
  pageSource: "omni.source",
  pagePath: "omni.path",
} as const;

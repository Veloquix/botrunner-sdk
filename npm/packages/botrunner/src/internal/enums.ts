import type {
  Answerer,
  ChannelType,
  ConnectCallOutcome,
  InvalidReason,
  MissedReason,
  QueueCallbackRefusal,
  QueueLeftReason,
  Speaker,
  ValidationFailure,
} from "../enums.js";

// Members are listed in the order BotRunner numbers them, so a numeric value can be read too.
export const channelTypes = ["Unknown", "Phone", "SMS", "Chat"] as const satisfies readonly ChannelType[];
export const speakers = ["Unknown", "User", "Bot", "LLM", "Runner", "Agent"] as const satisfies readonly Speaker[];
export const invalidReasons = ["Unknown", "Noise", "Silence", "NoMatch"] as const satisfies readonly InvalidReason[];
export const validationFailures = [
  "Unknown",
  "BelowMinLength",
  "AboveMaxLength",
  "FailedRegex",
  "NoDecimalsAllowed",
  "WrongIntent",
  "LowConfidence",
] as const satisfies readonly ValidationFailure[];
export const answerers = ["Unknown", "Human", "Machine", "Unsure", "NotChecked"] as const satisfies readonly Answerer[];
export const missedReasons = [
  "Unknown",
  "NoAnswer",
  "Busy",
  "Unavailable",
  "Cancelled",
  "Closed",
  "MissingSkill",
] as const satisfies readonly MissedReason[];
export const connectCallOutcomes = [
  "Unknown",
  "Connected",
  "NoAnswer",
  "Refused",
  "Unavailable",
  "Closed",
  "NotFound",
  "CallerHungUp",
] as const satisfies readonly ConnectCallOutcome[];
export const queueCallbackRefusals = [
  "Unknown",
  "NotWaiting",
  "NotOffered",
  "InvalidNumber",
  "QueueUnavailable",
] as const satisfies readonly QueueCallbackRefusal[];
export const queueLeftReasons = [
  "Unknown",
  "Left",
  "MaxWait",
  "NoAgents",
  "QueueClosed",
  "QueueUnavailable",
  "Ended",
  "QueueFull",
] as const satisfies readonly QueueLeftReason[];

/**
 * Reads an enum value without regard to case. Anything not in `members` becomes `"Unknown"`, so a
 * newer BotRunner never breaks an older bot.
 */
export function readEnum<T extends string>(members: readonly T[], value: unknown): T | "Unknown" {
  if (typeof value === "string") {
    const wanted = value.toUpperCase();
    return members.find((member) => member.toUpperCase() === wanted) ?? "Unknown";
  }

  if (typeof value === "number" && Number.isInteger(value)) {
    return members[value] ?? "Unknown";
  }

  return "Unknown";
}

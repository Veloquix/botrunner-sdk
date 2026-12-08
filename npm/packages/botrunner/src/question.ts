import type {
  AllowedInput,
  Choice,
  MenuOption,
  NlpEntity,
  NlpIntent,
  OtherInputs,
  QuestionAction,
  TextTimeouts,
  VoiceTimeouts,
} from "./actions.js";
import type { InputMode } from "./enums.js";

/** What `acceptNumber` takes. Lengths count digits. */
export interface AcceptNumberOptions {
  /** The fewest digits allowed. */
  minLength?: number | undefined;
  /** The most digits allowed. */
  maxLength?: number | undefined;
  /** Whether a decimal number is allowed. */
  allowDecimal?: boolean | undefined;
  /** A regular expression the answer must match. */
  pattern?: string | undefined;
  /** The phone key that ends keyed entry, e.g. "#". */
  finishKey?: string | undefined;
  /** Whether speech, the keypad, or both are accepted. Defaults to both. */
  mode?: InputMode | undefined;
}

/** What `acceptText` takes. */
export interface AcceptTextOptions {
  /** The shortest answer allowed. */
  minLength?: number | undefined;
  /** The longest answer allowed. */
  maxLength?: number | undefined;
  /** A regular expression the answer must match. */
  pattern?: string | undefined;
  /** The phone key that ends keyed entry, e.g. "#". */
  finishKey?: string | undefined;
  /** Whether speech, the keypad, or both are accepted. Defaults to both. */
  mode?: InputMode | undefined;
}

/** What `acceptNaturalLanguage` takes: give instructions, intents, entities, or any mix. */
export interface AcceptNaturalLanguageOptions {
  /** What you want to learn from the answer, in plain language. */
  instructions?: string | undefined;
  /** The intents to choose between. */
  intents?: NlpIntent[] | undefined;
  /** The values to extract. */
  entities?: NlpEntity[] | undefined;
}

/**
 * A question that has been queued. Chain the `accept…`, `allow…` and `show…` methods to say what a
 * valid answer looks like; the answer arrives as the next event. Only one question can be open at a
 * time, so make it the last action of the turn.
 */
export class Question {
  /** The queued action this builds on. */
  readonly action: QuestionAction;

  /** @internal */
  constructor(action: QuestionAction) {
    this.action = action;
  }

  /** Accepts a number, spoken or keyed. Lengths count digits. */
  acceptNumber(options: AcceptNumberOptions = {}): this {
    return this.with({ type: "NumericInput", ...options });
  }

  /** Accepts free text, optionally limited by length or a regular expression. */
  acceptText(options: AcceptTextOptions = {}): this {
    return this.with({ type: "StringInput", ...options });
  }

  /** Accepts a yes or a no. */
  acceptYesNo(options: { mode?: InputMode | undefined } = {}): this {
    return this.with({ type: "YesNoInput", ...options });
  }

  /** Accepts one option from a menu; each option is a phone key plus the words that also select it. */
  acceptMenu(...options: MenuOption[]): this {
    return this.with({ type: "DtmfInput", options });
  }

  /**
   * Has the answer interpreted for you: give instructions to follow, intents to choose between,
   * entities to extract, or any mix. Arrives as an NLPAnswerReceived event.
   */
  acceptNaturalLanguage(options: AcceptNaturalLanguageOptions = {}): this {
    return this.with({ type: "NlpInput", ...options });
  }

  /** Lets the person ask for help; arrives as a UserWantsHelp event. */
  allowHelp(): this {
    this.other().allowHelp = true;
    return this;
  }

  /** Lets the person say they do not know; arrives as a UserDoesntKnow event. */
  allowDontKnow(): this {
    this.other().allowDontKnow = true;
    return this;
  }

  /**
   * Lets the person ask for a moment. BotRunner says `onWaitMessage`, waits up to `maxMinutes`
   * (3 unless given), then says `onWaitEndedMessage`.
   */
  allowWait(onWaitMessage: string, onWaitEndedMessage: string, maxMinutes = 3): this {
    Object.assign(this.other(), { allowWait: true, onWaitMessage, onWaitEndedMessage, maxWaitInMinutes: maxMinutes });
    return this;
  }

  /** Web chat: shows yes and no buttons. */
  showYesNoButtons(labels: { yesLabel?: string | undefined; noLabel?: string | undefined } = {}): this {
    return this.with({ type: "WebchatYesNoInput", ...labels });
  }

  /** Web chat: shows a list of choices; the answer's value is the chosen option's value. */
  showChoices(...choices: Choice[]): this {
    return this.with({ type: "WebchatSelectionInput", options: choices });
  }

  /** Web chat: shows a date picker. Dates are ISO strings such as `2026-01-31`. */
  showDatePicker(range: { minimum?: string | undefined; maximum?: string | undefined } = {}): this {
    return this.with({ type: "WebchatDateInput", ...range });
  }

  /**
   * Web chat: shows a time picker. Times are ISO strings such as `09:00:00`; `stepSeconds` is the
   * spacing between the times offered (60 unless given).
   */
  showTimePicker(
    options: { minimum?: string | undefined; maximum?: string | undefined; stepSeconds?: number | undefined } = {},
  ): this {
    return this.with({ type: "WebchatTimeInput", ...options });
  }

  /** Web chat: shows an email field. */
  showEmailField(): this {
    return this.with({ type: "WebchatEmailInput" });
  }

  /** Web chat: shows a phone number field. */
  showPhoneNumberField(): this {
    return this.with({ type: "WebchatPhoneNumberInput" });
  }

  /**
   * Web chat: asks the person to phone in and keeps the chat open while they do. Pair it with
   * `conversation.expectContacts(...)` so their call joins this conversation. `numberToCall`
   * defaults to the bot's own voice line; `instructions` are shown beside the number.
   */
  showCallIn(options: { numberToCall?: string | undefined; instructions?: string | undefined } = {}): this {
    return this.with({ type: "WebchatCallInInput", ...options });
  }

  /** Adds an input you built yourself. */
  with(input: AllowedInput): this {
    this.inputs().push(input);
    return this;
  }

  /**
   * Phone: how long to wait in silence before giving up on an answer, and how long a pause ends one.
   * A member left out keeps the default.
   */
  withVoiceTimeouts(timeouts: VoiceTimeouts): this {
    this.action.voiceTimeouts = { ...timeouts };
    return this;
  }

  /**
   * Web chat: how long to wait for an answer (zero waits forever) and how long to keep collecting
   * follow-up messages as one answer. A member left out keeps the default.
   */
  withChatTimeouts(timeouts: TextTimeouts): this {
    this.action.chatTimeouts = { ...timeouts };
    return this;
  }

  /** Text messages: the same as {@link Question.withChatTimeouts}. */
  withSmsTimeouts(timeouts: TextTimeouts): this {
    this.action.smsTimeouts = { ...timeouts };
    return this;
  }

  private inputs(): AllowedInput[] {
    return (this.action.allowedInputs ??= []);
  }

  private other(): OtherInputs {
    let other = this.inputs().find((input) => input.type === "OtherInputs");
    if (!other) {
      other = { type: "OtherInputs" };
      this.inputs().push(other);
    }

    return other;
  }
}

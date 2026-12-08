import { WellKnown } from "./internal/wellKnown.js";
import type { Variables } from "./variables.js";

/**
 * Who is on the other end of a web chat, email or text conversation, refreshed from every message they
 * send. The identity members are only filled in when {@link Sender.isVerified} is true; everything else
 * is supplied by the sender and proves nothing about who they are.
 */
export class Sender {
  readonly #variables: Variables;

  /** @internal */
  constructor(variables: Variables) {
    this.#variables = variables;
  }

  /** True when the message carried an identity that was verified before it reached the bot. */
  get isVerified(): boolean {
    return this.#variables.get(WellKnown.userVerified)?.toLowerCase() === "true";
  }

  /** The verified user's id. */
  get id(): string | undefined {
    return this.#variables.get(WellKnown.userId);
  }

  /** The verified user's name. */
  get name(): string | undefined {
    return this.#variables.get(WellKnown.userName);
  }

  /** The verified user's email address. */
  get email(): string | undefined {
    return this.#variables.get(WellKnown.userEmail);
  }

  /** The verified user's phone number. */
  get phone(): string | undefined {
    return this.#variables.get(WellKnown.userPhone);
  }

  /** The verified user's locale. */
  get locale(): string | undefined {
    return this.#variables.get(WellKnown.userLocale);
  }

  /** One of the verified user's extra attributes, or `undefined`. */
  attribute(name: string): string | undefined {
    return this.#variables.get(WellKnown.userAttributePrefix + name);
  }

  /** How the message arrived, e.g. `webchat`, `email`, `sms`. */
  get channel(): string | undefined {
    return this.#variables.get(WellKnown.senderChannel);
  }

  /** Where it came from: the email address, the phone number, or the web chat's id. */
  get address(): string | undefined {
    return this.#variables.get(WellKnown.senderAddress);
  }

  /** The email subject, when there is one. */
  get subject(): string | undefined {
    return this.#variables.get(WellKnown.senderSubject);
  }

  /** The code the person typed in before the chat opened, when the chat asked for one. */
  get code(): string | undefined {
    return this.#variables.get(WellKnown.senderCode);
  }

  /** The page the web chat was opened on, without query string. */
  get pageUrl(): string | undefined {
    return this.#variables.get(WellKnown.pageUrl);
  }

  /** The source of the page the web chat was opened on. */
  get pageSource(): string | undefined {
    return this.#variables.get(WellKnown.pageSource);
  }

  /** The path of the page the web chat was opened on. */
  get pagePath(): string | undefined {
    return this.#variables.get(WellKnown.pagePath);
  }
}

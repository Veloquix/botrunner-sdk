/**
 * The bot's wording, by message key and language, so one bot can serve several languages. Fill it once
 * at startup and read from it with `conversation.text(key)`.
 */
export class MessageCatalog {
  readonly #messages = new Map<string, Map<string, string>>();

  /** Creates a catalog, optionally filled from an object of message key to wording by language code. */
  constructor(messages?: Readonly<Record<string, Readonly<Record<string, string>>>>) {
    for (const [key, textByLanguage] of Object.entries(messages ?? {})) {
      this.add(key, textByLanguage);
    }
  }

  /**
   * Adds or replaces the wording of a message: either one language at a time
   * (`add("greeting", "en-US", "Hello")`) or several at once, keyed by language code
   * (`add("greeting", { "en-US": "Hello", "es-MX": "Hola" })`).
   */
  add(key: string, languageCode: string, text: string): this;
  add(key: string, textByLanguage: Readonly<Record<string, string>>): this;
  add(key: string, languageOrTexts: string | Readonly<Record<string, string>>, text?: string): this {
    let byLanguage = this.#messages.get(key);
    if (!byLanguage) {
      byLanguage = new Map();
      this.#messages.set(key, byLanguage);
    }

    if (typeof languageOrTexts === "string") {
      byLanguage.set(languageOrTexts, text ?? "");
    } else {
      for (const [languageCode, wording] of Object.entries(languageOrTexts)) {
        byLanguage.set(languageCode, wording);
      }
    }

    return this;
  }

  /** The wording of a message in a language, or `undefined` when there is none. */
  find(key: string, languageCode: string): string | undefined {
    return this.#messages.get(key)?.get(languageCode);
  }
}

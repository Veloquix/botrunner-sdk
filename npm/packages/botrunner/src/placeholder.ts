/** Builds placeholders that BotRunner fills in wherever it speaks, sends, or prompts with your text. */
export const Placeholder = {
  /** Replaced with the conversation variable's value; an unknown variable becomes empty. */
  variable(name: string): string {
    return `$V{${name}}`;
  },

  /**
   * Replaced with the application secret's value, which is then masked out of the transcript.
   * An unknown secret becomes empty.
   */
  secret(name: string): string {
    return `$S{${name}}`;
  },
} as const;

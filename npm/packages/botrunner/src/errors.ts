/** Thrown when the SDK is misconfigured, used incorrectly, or BotRunner refuses a request. */
export class BotRunnerError extends Error {
  /** Creates the error; pass the underlying error as `options.cause` when there is one. */
  constructor(message: string, options?: ErrorOptions) {
    super(message, options);
    this.name = "BotRunnerError";
  }
}

/** Thrown when the SDK is misconfigured, used incorrectly, or BotRunner refuses a request. */
export class BotRunnerError extends Error {
  /** Creates the error; pass the underlying error as `options.cause` when there is one. */
  constructor(message: string, options?: ErrorOptions) {
    super(message, options);
    this.name = "BotRunnerError";
  }
}

/** Thrown when Veloquix did not start a call, or could not be reached. The message says which and why. */
export class OutboundCallError extends BotRunnerError {
  /** The HTTP status Veloquix answered with, when it answered. */
  readonly status: number | undefined;

  /** Creates the error; pass the underlying error as `options.cause` when there is one. */
  constructor(message: string, status?: number, options?: ErrorOptions) {
    super(message, options);
    this.name = "OutboundCallError";
    this.status = status;
  }
}

import { OutboundCallError } from "./errors.js";

const defaultEndpoint = "https://omni-ingress.live.veloquix.com";
const defaultAuthority = "https://auth.veloquix.com";
const requestTimeoutMs = 15_000;

/** How {@link OutboundCalls} reaches Veloquix, and as which application. */
export interface OutboundCallsOptions {
  /** Your Veloquix account id. */
  accountId?: string | undefined;
  /** Your bot's application id. */
  applicationId?: string | undefined;
  /** Your application's client id, from the portal. */
  clientId?: string | undefined;
  /** Your application's client secret. Keep it in your server's secret store. */
  clientSecret?: string | undefined;
  /** Instead of `clientId` and `clientSecret`: your own way of getting an application token. */
  tokenProvider?: (() => string | Promise<string>) | undefined;
  /** Where calls are started. Leave this alone unless Veloquix tells you otherwise. */
  endpoint?: string | undefined;
  /** Where application tokens come from. Leave this alone unless Veloquix tells you otherwise. */
  authority?: string | undefined;
  /** A fetch implementation to use instead of the global one. */
  fetch?: typeof globalThis.fetch | undefined;
}

/** A call for the bot to place. */
export interface OutboundCall {
  /** The number to call, in E.164 form. */
  to: string;
  /** The caller ID: one of the bot's own voice numbers, in E.164 form. */
  from: string;
  /** How long to let it ring, 1 to 120 seconds. Keep it short enough to stay out of voicemail. Defaults to 30. */
  timeoutSeconds?: number | undefined;
  /** Whether to work out, once the call is answered, if a person or a machine picked up. Defaults to true. */
  detectAnsweringMachine?: boolean | undefined;
  /** The action name your handler sees for this dial. Optional. */
  actionName?: string | undefined;
}

/**
 * A dial that is under way. Nothing has been answered yet: your handler hears `OutboundCallStarted` or
 * `ConnectionMissed` next, under this conversation.
 */
export interface StartedCall {
  /** The conversation the call belongs to. */
  conversationId: string;
  /** The connection the phone call belongs to once it is answered. */
  connectionId?: string;
}

/**
 * Starts a phone call from your own code when no conversation is open: a reminder at nine, an alert when a
 * job fails. (Inside a conversation, return an `OutboundDial` action instead.) The bot calls `to` from one of
 * its own numbers, and everything that follows reaches your handler like any other conversation. Outbound
 * calling must be enabled for the application. Make one and keep it: it is safe to share between requests,
 * and holds the application's token between calls.
 *
 * @example
 * const calls = new OutboundCalls({ accountId: "7", applicationId: "…", clientId: "…", clientSecret: "…" });
 * const call = await calls.start({ to: "+12145550100", from: "+12145550199" });
 */
export class OutboundCalls {
  readonly #options: OutboundCallsOptions;
  readonly #fetch: typeof globalThis.fetch;
  readonly #url: string;
  readonly #authority: string;
  #token: { value: string; expires: number } | undefined;

  /** Throws an {@link OutboundCallError} straight away when the options cannot work. */
  constructor(options: OutboundCallsOptions) {
    if (isBlank(options?.accountId) || isBlank(options.applicationId)) {
      throw new OutboundCallError("Set accountId and applicationId: the bot that places the call.");
    }
    if (!options.tokenProvider && (isBlank(options.clientId) || isBlank(options.clientSecret))) {
      throw new OutboundCallError(
        "Set clientId and clientSecret, from the application's page in the portal (or tokenProvider).",
      );
    }

    const endpoint = isBlank(options.endpoint) ? defaultEndpoint : options.endpoint;
    const authority = isBlank(options.authority) ? defaultAuthority : options.authority;
    this.#options = options;
    this.#fetch = options.fetch ?? globalThis.fetch.bind(globalThis);
    this.#url =
      `${trimEnd(endpoint)}/v1/accounts/${encodeURIComponent(options.accountId.trim())}` +
      `/applications/${encodeURIComponent(options.applicationId.trim())}/outbound/calls`;
    this.#authority = trimEnd(authority);
  }

  /**
   * Starts the call and resolves as soon as it is ringing out, not when it is answered. Rejects with an
   * {@link OutboundCallError} when Veloquix did not start the call, or could not be reached.
   */
  async start(call: OutboundCall): Promise<StartedCall> {
    if (isBlank(call?.to) || isBlank(call.from)) {
      throw new OutboundCallError(
        "to and from are both required: the number to call, and the bot's number to call from.",
      );
    }

    const body = JSON.stringify({
      to: call.to,
      from: call.from,
      timeout: call.timeoutSeconds ?? 30,
      useAMD: call.detectAnsweringMachine ?? true,
      ...(isBlank(call.actionName) ? {} : { name: call.actionName }),
    });

    let response = await this.#post(body, false);
    if (response.status === 401) {
      // The token may have been revoked or outlived its welcome: once more with a new one.
      response = await this.#post(body, true);
    }
    const status = response.status;
    const text = await response.text().catch(() => "");

    switch (status) {
      case 200:
      case 202: {
        const started = parse(text);
        const conversationId = started?.conversationId;
        if (typeof conversationId !== "string" || conversationId === "") {
          throw new OutboundCallError("Veloquix answered without a conversation.", status);
        }
        const connectionId = started?.connectionId;
        return typeof connectionId === "string" ? { conversationId, connectionId } : { conversationId };
      }
      case 400:
        throw new OutboundCallError(`Veloquix did not start the call (400): ${clip(text)}`, 400);
      case 401:
        throw new OutboundCallError(
          "Veloquix refused the application's token (401). Check the client id and secret.",
          401,
        );
      case 403:
        throw new OutboundCallError(
          "Veloquix refused the call (403): the client id and secret belong to a different application than accountId and applicationId name.",
          403,
        );
      case 503:
        throw new OutboundCallError("Veloquix could not start the call right now (503). Try again shortly.", 503);
      default:
        throw new OutboundCallError(`Starting the call failed (${status}): ${clip(text)}`, status);
    }
  }

  async #post(body: string, fresh: boolean): Promise<Response> {
    return this.#send(this.#url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        Authorization: `Bearer ${await this.#bearer(fresh)}`,
      },
      body,
    });
  }

  async #bearer(fresh: boolean): Promise<string> {
    if (this.#options.tokenProvider) {
      return this.#options.tokenProvider();
    }
    if (!fresh && this.#token && this.#token.expires > Date.now()) {
      return this.#token.value;
    }
    this.#token = undefined;

    const response = await this.#send(`${this.#authority}/connect/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded", Accept: "application/json" },
      body: new URLSearchParams({
        grant_type: "client_credentials",
        client_id: this.#options.clientId ?? "",
        client_secret: this.#options.clientSecret ?? "",
      }).toString(),
    });
    const text = await response.text().catch(() => "");
    const granted = parse(text);
    const token = granted?.access_token;
    if (response.status !== 200 || typeof token !== "string" || token === "") {
      const why = words(granted?.error_description) ?? words(granted?.error) ?? clip(text);
      throw new OutboundCallError(
        `Veloquix would not issue a token for the application (${response.status}): ${why}`,
        response.status,
      );
    }
    const seconds = typeof granted?.expires_in === "number" ? granted.expires_in : 300;
    // Renewed a minute early, so a token is never used in its last moments.
    this.#token = { value: token, expires: Date.now() + Math.max(seconds - 60, 0) * 1000 };
    return token;
  }

  async #send(url: string, init: RequestInit): Promise<Response> {
    try {
      return await this.#fetch(url, { ...init, signal: AbortSignal.timeout(requestTimeoutMs) });
    } catch (error) {
      throw new OutboundCallError(
        `Veloquix could not be reached at ${new URL(url).origin}: ${error instanceof Error ? error.message : String(error)}`,
        undefined,
        { cause: error },
      );
    }
  }
}

function isBlank(text: string | undefined): text is undefined {
  return typeof text !== "string" || text.trim() === "";
}

function trimEnd(url: string): string {
  return url.replace(/\/+$/, "");
}

function clip(text: string): string {
  return text.trim().slice(0, 300);
}

function words(value: unknown): string | undefined {
  return typeof value === "string" ? value : undefined;
}

function parse(text: string): Record<string, unknown> | undefined {
  try {
    const parsed = JSON.parse(text) as unknown;
    return parsed && typeof parsed === "object" && !Array.isArray(parsed)
      ? (parsed as Record<string, unknown>)
      : undefined;
  } catch {
    return undefined;
  }
}

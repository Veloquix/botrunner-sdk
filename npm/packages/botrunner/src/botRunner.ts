import { Buffer } from "node:buffer";
import type { IncomingMessage, ServerResponse } from "node:http";
import { Conversation } from "./conversation.js";
import { BotRunnerError } from "./errors.js";
import { TokenValidator, type FetchKeys } from "./internal/tokenValidator.js";
import type { MessageCatalog } from "./messages.js";
import { runHandler, type BotHandler } from "./router.js";

const jsonContentType = "application/json";

/** Where the SDK reports the calls it refuses. `console` fits. */
export interface BotRunnerLogger {
  /** Reports a refused or failed call. The token itself is never passed. */
  warn(message: string, ...details: unknown[]): void;
}

/** How the SDK recognizes calls from BotRunner that are meant for your bot. */
export interface BotRunnerOptions {
  /** Your Veloquix account id. Calls for any other account are refused. */
  accountId?: string | undefined;
  /** Your bot's application id. Calls for any other application are refused. */
  applicationId?: string | undefined;
  /**
   * Decides which calls to accept when one endpoint serves several bots: receives the call's account
   * id and application id and returns true to accept it. Replaces the two fixed ids above.
   */
  authorize?: ((accountId: string, applicationId: string) => boolean) | undefined;
  /** Who issues BotRunner's credentials. Leave this alone unless Veloquix tells you otherwise. */
  authority?: string | undefined;
  /** The bot's wording by key and language; read it with `conversation.text(key)`. */
  messages?: MessageCatalog | undefined;
  /** Where refused calls are reported, at warning level. Defaults to `console`. */
  logger?: BotRunnerLogger | undefined;
}

/** One webhook call, as received by whatever serves your endpoint. */
export interface WebhookCall {
  /** The request's `Authorization` header. */
  authorization: string | null | undefined;
  /** The request's body: the JSON text, its bytes, or the object a body parser already made of it. */
  body: string | Uint8Array | object | null | undefined;
}

/** What to send back to BotRunner: an HTTP status and, on success, a JSON body to send as `application/json`. */
export interface WebhookResult {
  /** The HTTP status to answer with. */
  status: number;
  /** The JSON text to answer with, when there is any. */
  body?: string;
}

/** Receives BotRunner's webhook calls: checks the caller, runs your bot, and produces the reply. */
export interface BotRunner {
  /**
   * Processes one call without depending on a web framework. Resolves to 401 when the caller is not
   * BotRunner or the call is for another bot, 400 when the body is unreadable, and 200 with the reply
   * otherwise. Errors thrown by your handler are not caught.
   */
  handle(call: WebhookCall, handler: BotHandler): Promise<WebhookResult>;

  /**
   * Makes a function from `Request` to `Response` for runtimes built on the Fetch API. Errors thrown
   * by your handler are not caught.
   */
  fetch(handler: BotHandler): (request: Request) => Promise<Response>;

  /**
   * Makes a request listener for `node:http`. There is nothing to pass an error to here, so an error
   * thrown by your handler is answered with 500 and reported to the logger.
   */
  node(handler: BotHandler): (request: IncomingMessage, response: ServerResponse) => Promise<void>;
}

/**
 * Sets up the receiving end of your bot's webhook. Give it your account id and application id (or an
 * `authorize` function); it throws straight away when the options cannot work.
 */
export function createBotRunner(options: BotRunnerOptions): BotRunner {
  return createBotRunnerWith(options);
}

/** @internal The same as {@link createBotRunner}, with the fetching of signing keys replaceable for tests. */
export function createBotRunnerWith(options: BotRunnerOptions, fetchKeys?: FetchKeys): BotRunner {
  validate(options);

  const logger = options.logger ?? console;
  const tokens = new TokenValidator(options, logger, fetchKeys);

  async function handle(call: WebhookCall, handler: BotHandler): Promise<WebhookResult> {
    const caller = await tokens.validate(call.authorization);
    if (!caller) {
      return { status: 401 };
    }

    let conversation: Conversation;
    try {
      conversation = Conversation.fromJson(readBody(call.body), {
        accountId: caller.accountId,
        applicationId: caller.applicationId,
        messages: options.messages,
      });
    } catch (error) {
      if (!(error instanceof BotRunnerError)) {
        throw error;
      }

      logger.warn("BotRunner webhook refused: the request body could not be read.", error);
      return { status: 400 };
    }

    await runHandler(handler, conversation);
    return { status: 200, body: conversation.toResponseJson() };
  }

  return {
    handle,

    fetch(handler) {
      return async (request) => {
        if (request.method !== "POST") {
          return new Response(null, { status: 405, headers: { allow: "POST" } });
        }

        const result = await handle(
          { authorization: request.headers.get("authorization"), body: await request.text() },
          handler,
        );
        return result.body === undefined
          ? new Response(null, { status: result.status })
          : new Response(result.body, { status: result.status, headers: { "content-type": jsonContentType } });
      };
    },

    node(handler) {
      return async (request, response) => {
        if (request.method !== "POST") {
          response.writeHead(405, { allow: "POST" }).end();
          return;
        }

        try {
          const chunks: Uint8Array[] = [];
          for await (const chunk of request) {
            chunks.push(typeof chunk === "string" ? Buffer.from(chunk) : (chunk as Uint8Array));
          }

          const result = await handle(
            { authorization: request.headers.authorization, body: Buffer.concat(chunks) },
            handler,
          );
          if (result.body === undefined) {
            response.writeHead(result.status).end();
          } else {
            response.writeHead(result.status, { "content-type": jsonContentType }).end(result.body);
          }
        } catch (error) {
          logger.warn("BotRunner webhook failed: the bot threw an error.", error);
          if (!response.headersSent) {
            response.writeHead(500);
          }

          response.end();
        }
      };
    },
  };
}

function validate(options: BotRunnerOptions): void {
  if (!options.authorize && (isBlank(options.accountId) || isBlank(options.applicationId))) {
    throw new BotRunnerError("Set accountId and applicationId (or authorize) before starting the bot.");
  }

  if (options.authority !== undefined && !isHttps(options.authority)) {
    throw new BotRunnerError("Authority must be an https URL.");
  }
}

function isBlank(text: string | undefined): boolean {
  return typeof text !== "string" || text.trim() === "";
}

function isHttps(url: string): boolean {
  try {
    return new URL(url).protocol === "https:";
  } catch {
    return false;
  }
}

function readBody(body: WebhookCall["body"]): string | object {
  if (body instanceof Uint8Array) {
    try {
      return new TextDecoder("utf-8", { fatal: true }).decode(body);
    } catch (error) {
      throw new BotRunnerError("The webhook request is not UTF-8 text.", { cause: error });
    }
  }

  // Conversation.fromJson reports an empty body.
  return body ?? "null";
}

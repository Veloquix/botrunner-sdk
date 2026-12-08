import type { IncomingMessage, ServerResponse } from "node:http";
import type { BotHandler, BotRunner } from "@veloquix/botrunner";

/** The request as Express hands it over; `body` is whatever a body parser left there, if one ran. */
export type ExpressRequest = IncomingMessage & { body?: unknown };

/** An Express request handler, written without Express's own types so it fits Express 4 and 5 alike. */
export type ExpressHandler = (request: ExpressRequest, response: ServerResponse, next: (error?: unknown) => void) => void;

/**
 * Makes an Express handler that receives BotRunner's webhook calls for your bot. Mount it with
 * `app.post(path, botRunnerExpress(bot, handler))` and give that URL to Veloquix as your bot's
 * webhook. It works whether or not a body parser such as `express.json()` ran first, and passes an
 * error thrown by your handler to `next`.
 */
export function botRunnerExpress(bot: BotRunner, handler: BotHandler): ExpressHandler {
  return (request, response, next) => {
    respond(bot, handler, request, response).catch(next);
  };
}

async function respond(
  bot: BotRunner,
  handler: BotHandler,
  request: ExpressRequest,
  response: ServerResponse,
): Promise<void> {
  // A body parser that took the request has read the stream; otherwise the body is still there to read.
  const body = request.readableDidRead ? parsedBody(request.body) : await readStream(request);
  const result = await bot.handle({ authorization: request.headers.authorization, body }, handler);

  response.statusCode = result.status;
  if (result.body === undefined) {
    response.end();
  } else {
    response.setHeader("content-type", "application/json");
    response.end(result.body);
  }
}

function parsedBody(body: unknown): string | Uint8Array | object | undefined {
  return typeof body === "string" || (typeof body === "object" && body !== null) ? body : undefined;
}

async function readStream(request: IncomingMessage): Promise<Uint8Array> {
  const chunks: Uint8Array[] = [];
  for await (const chunk of request) {
    chunks.push(typeof chunk === "string" ? Buffer.from(chunk) : (chunk as Uint8Array));
  }

  return Buffer.concat(chunks);
}

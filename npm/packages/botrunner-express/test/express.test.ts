import type { Server } from "node:http";
import type { AddressInfo } from "node:net";
import express from "express";
import express4 from "express4";
import { expect, test } from "vitest";
import type { BotHandler, BotRunner, WebhookCall } from "@veloquix/botrunner";
import { BotRouter, Conversation } from "@veloquix/botrunner";
import { botRunnerExpress } from "../src/index.js";

const requestBody = JSON.stringify({
  conversationId: "00000000-0000-0000-0000-000000000001",
  state: { type: "Ready", channel: "Chat" },
});

const greeter = new BotRouter().otherwise((conversation) => {
  conversation.say("greeting", "Hello!");
});

/** Stands in for the core: accepts one fixed token and records the bodies it was handed. */
function fakeBot(): BotRunner & { bodies: WebhookCall["body"][] } {
  const bodies: WebhookCall["body"][] = [];
  const unused = () => {
    throw new Error("Not used by the Express adapter.");
  };

  return {
    bodies,
    fetch: unused,
    node: unused,
    async handle(call, handler: BotHandler) {
      bodies.push(call.body);
      if (call.authorization !== "Bearer good") {
        return { status: 401 };
      }

      let conversation: Conversation;
      try {
        const body = call.body instanceof Uint8Array ? new TextDecoder().decode(call.body) : (call.body ?? "null");
        conversation = Conversation.fromJson(body);
      } catch {
        return { status: 400 };
      }

      await (typeof handler === "function" ? handler(conversation) : handler.handle(conversation));
      return { status: 200, body: conversation.toResponseJson() };
    },
  };
}

type Framework = typeof express;
type Parser = (framework: Framework) => ReturnType<Framework["json"]> | undefined;

const frameworks: [string, Framework][] = [
  ["Express 5", express],
  ["Express 4", express4],
];

const parsers: [string, Parser][] = [
  ["no body parser", () => undefined],
  ["express.json()", (framework) => framework.json()],
  ["express.text()", (framework) => framework.text({ type: "*/*" })],
  ["express.raw()", (framework) => framework.raw({ type: "*/*" })],
];

async function serve(framework: Framework, parser: Parser, bot: BotRunner, handler: BotHandler) {
  const app = framework();
  const middleware = parser(framework);
  if (middleware) {
    app.use(middleware);
  }

  let failure: unknown;
  app.post("/botrunner", botRunnerExpress(bot, handler));
  app.use((error: unknown, _request: express.Request, response: express.Response, next: express.NextFunction) => {
    void next;
    failure = error;
    response.status(500).end();
  });

  const server = await new Promise<Server>((resolve) => {
    const listening = app.listen(0, "127.0.0.1", () => resolve(listening));
  });
  const url = `http://127.0.0.1:${(server.address() as AddressInfo).port}/botrunner`;

  return {
    failure: () => failure,
    post: (body: string, headers: Record<string, string> = {}) =>
      fetch(url, {
        method: "POST",
        headers: { authorization: "Bearer good", "content-type": "application/json", ...headers },
        body,
      }),
    close: () => new Promise((resolve) => server.close(resolve)),
  };
}

for (const [frameworkName, framework] of frameworks) {
  for (const [parserName, parser] of parsers) {
    test(`${frameworkName} with ${parserName}: replies to a call`, async () => {
      const bot = fakeBot();
      const app = await serve(framework, parser, bot, greeter);

      try {
        const response = await app.post(requestBody);

        expect(response.status).toBe(200);
        expect(response.headers.get("content-type")).toBe("application/json");
        const reply = (await response.json()) as { actions: { type: string; message: string; channelType: string }[] };
        expect(reply.actions).toHaveLength(1);
        expect(reply.actions[0]).toMatchObject({ type: "Talk", message: "Hello!", channelType: "Chat" });
      } finally {
        await app.close();
      }
    });

    test(`${frameworkName} with ${parserName}: passes refusals through`, async () => {
      const bot = fakeBot();
      const app = await serve(framework, parser, bot, greeter);

      try {
        const refused = await app.post(requestBody, { authorization: "Bearer bad" });
        expect(refused.status).toBe(401);
        expect(await refused.text()).toBe("");

        // A body the parser did not take (wrong content type) or an empty one is still handed on.
        expect((await app.post("", { "content-type": "text/plain" })).status).toBe(400);
        expect((await app.post("{ nope", { "content-type": "text/plain" })).status).toBe(400);
        expect((await app.post("{}")).status).toBe(200);
      } finally {
        await app.close();
      }
    });

    test(`${frameworkName} with ${parserName}: passes handler errors to next`, async () => {
      const bug = new RangeError("bot bug");
      const app = await serve(framework, parser, fakeBot(), () => {
        throw bug;
      });

      try {
        expect((await app.post(requestBody)).status).toBe(500);
        expect(app.failure()).toBe(bug);
      } finally {
        await app.close();
      }
    });
  }
}

test("a parsed body is handed on as it is, an unparsed one as bytes", async () => {
  const parsedBot = fakeBot();
  const parsed = await serve(express, (framework) => framework.json(), parsedBot, greeter);
  const rawBot = fakeBot();
  const raw = await serve(express, () => undefined, rawBot, greeter);

  try {
    await parsed.post(requestBody);
    await raw.post(requestBody);

    expect(parsedBot.bodies[0]).toStrictEqual(JSON.parse(requestBody));
    expect(new TextDecoder().decode(rawBot.bodies[0] as Uint8Array)).toBe(requestBody);
  } finally {
    await parsed.close();
    await raw.close();
  }
});

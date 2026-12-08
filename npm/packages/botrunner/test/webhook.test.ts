import { generateKeyPairSync, type KeyObject } from "node:crypto";
import { createServer } from "node:http";
import type { AddressInfo } from "node:net";
import { SignJWT } from "jose";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { createBotRunnerWith } from "../src/botRunner.js";
import {
  BotRouter,
  BotRunnerError,
  createBotRunner,
  type BotRunner,
  type BotRunnerOptions,
  type Conversation,
  type WebhookResponse,
} from "../src/index.js";
import { read } from "./fixtures.js";

const issuer = "https://auth.veloquix.com/";
const signingKey = generateKeyPairSync("rsa", { modulusLength: 2048 });
const otherKey = generateKeyPairSync("rsa", { modulusLength: 2048 });
const keysJson = JSON.stringify({
  keys: [{ ...signingKey.publicKey.export({ format: "jwk" }), kid: "test-key", use: "sig", alg: "RS256" }],
});

const bot = new BotRouter().otherwise((conversation) => {
  conversation.say("greeting", "Hello!");
});

let keyFetches = 0;
let warnings: string[] = [];

beforeEach(() => {
  keyFetches = 0;
  warnings = [];
});

afterEach(() => {
  vi.useRealTimers();
});

function webhook(options: BotRunnerOptions = {}): BotRunner {
  return createBotRunnerWith(
    {
      accountId: "1001",
      applicationId: "App-1",
      logger: { warn: (message) => warnings.push(message) },
      ...options,
    },
    async (url) => {
      keyFetches++;
      expect(url.href).toBe("https://auth.veloquix.com/.well-known/jwks");
      return keysJson;
    },
  );
}

interface TokenOptions {
  accountId?: string | number;
  applicationId?: string;
  issuer?: string;
  expires?: number;
  key?: KeyObject;
  kid?: string;
}

const now = () => Math.floor(Date.now() / 1000);

async function token(options: TokenOptions = {}): Promise<string> {
  const expires = options.expires ?? now() + 300;
  const jwt = await new SignJWT({
    AccountId: options.accountId ?? "1001",
    ApplicationId: options.applicationId ?? "app-1",
  })
    .setProtectedHeader({ alg: "RS256", kid: options.kid ?? "test-key" })
    .setIssuer(options.issuer ?? issuer)
    .setNotBefore(expires - 600)
    .setExpirationTime(expires)
    .sign(options.key ?? signingKey.privateKey);
  return `Bearer ${jwt}`;
}

const body = (name = "requests/call-received.json") => read(name);

async function status(runner: BotRunner, authorization: string | null | undefined): Promise<number> {
  return (await runner.handle({ authorization, body: body() }, bot)).status;
}

test("a valid call runs the bot and replies", async () => {
  const result = await webhook().handle({ authorization: await token(), body: body() }, bot);

  expect(result.status).toBe(200);
  const response = JSON.parse(result.body ?? "") as WebhookResponse;
  expect(response.actions[0]?.type).toBe("Talk");
  expect(response.actions[0]?.message).toBe("Hello!");
  expect(response.conversationId).toBe("00000000-0000-0000-0000-000000000001");
  expect(warnings).toEqual([]);
});

test("the body may be text, bytes or already parsed", async () => {
  const runner = webhook();
  const authorization = await token();

  for (const form of [body(), new TextEncoder().encode(body()), JSON.parse(body()) as object]) {
    expect((await runner.handle({ authorization, body: form }, bot)).status).toBe(200);
  }
});

test("the handler sees who the call is for", async () => {
  let seen: Conversation | undefined;
  await webhook().handle({ authorization: await token(), body: body() }, (conversation) => {
    seen = conversation;
  });

  expect(seen?.accountId).toBe("1001");
  expect(seen?.applicationId).toBe("app-1");
});

test("ids in the token may be numbers", async () => {
  expect(await status(webhook(), await token({ accountId: 1001 }))).toBe(200);
});

test("keys are fetched once and reused", async () => {
  const runner = webhook();

  await runner.handle({ authorization: await token(), body: body() }, bot);
  await runner.handle({ authorization: await token(), body: body() }, bot);

  expect(keyFetches).toBe(1);
});

test("an unknown key is looked for again, but not straight away", async () => {
  const runner = webhook();

  expect(await status(runner, await token())).toBe(200);
  expect(await status(runner, await token({ kid: "rotated" }))).toBe(401);
  expect(keyFetches).toBe(1);
});

test("a rotated key is picked up once the keys may be fetched again", async () => {
  vi.useFakeTimers({ toFake: ["Date"] });
  const rotatedKeysJson = JSON.stringify({
    keys: [{ ...otherKey.publicKey.export({ format: "jwk" }), kid: "rotated", use: "sig", alg: "RS256" }],
  });
  let fetches = 0;
  const runner = createBotRunnerWith(
    { accountId: "1001", applicationId: "app-1", logger: { warn: () => {} } },
    async () => (++fetches === 1 ? keysJson : rotatedKeysJson),
  );
  const rotated = () => token({ kid: "rotated", key: otherKey.privateKey });

  expect(await status(runner, await token())).toBe(200);
  expect(await status(runner, await rotated())).toBe(401);
  expect(fetches).toBe(1);

  vi.advanceTimersByTime(31_000);
  expect(await status(runner, await rotated())).toBe(200);
  expect(await status(runner, await rotated())).toBe(200);
  expect(fetches).toBe(2);
});

test.each([null, undefined, "", "Basic abc", "Bearer not-a-token", "Bearer a b"])(
  "a missing or malformed token is refused: %s",
  async (header) => {
    expect(await status(webhook(), header)).toBe(401);
    expect(warnings).toHaveLength(1);
  },
);

test("the wrong account or application is refused", async () => {
  expect(await status(webhook(), await token({ accountId: "2002" }))).toBe(401);
  expect(await status(webhook(), await token({ applicationId: "app-2" }))).toBe(401);
});

test("the wrong issuer, an expired token or a forged one is refused", async () => {
  expect(await status(webhook(), await token({ issuer: "https://auth.example.test/" }))).toBe(401);
  expect(await status(webhook(), await token({ expires: now() - 3600 }))).toBe(401);
  expect(await status(webhook(), await token({ key: otherKey.privateKey }))).toBe(401);
});

test("the clock may be five minutes off", async () => {
  expect(await status(webhook(), await token({ expires: now() - 240 }))).toBe(200);
  expect(await status(webhook(), await token({ expires: now() - 360 }))).toBe(401);
});

test("only RS256 signatures are accepted", async () => {
  const header = Buffer.from(JSON.stringify({ alg: "none", kid: "test-key" })).toString("base64url");
  const claims = Buffer.from(
    JSON.stringify({ iss: issuer, exp: now() + 300, AccountId: "1001", ApplicationId: "app-1" }),
  ).toString("base64url");
  const hmac = await new SignJWT({ AccountId: "1001", ApplicationId: "app-1" })
    .setProtectedHeader({ alg: "HS256", kid: "test-key" })
    .setIssuer(issuer)
    .setExpirationTime(now() + 300)
    .sign(new TextEncoder().encode(keysJson));
  const pss = await new SignJWT({ AccountId: "1001", ApplicationId: "app-1" })
    .setProtectedHeader({ alg: "PS256", kid: "test-key" })
    .setIssuer(issuer)
    .setExpirationTime(now() + 300)
    .sign(signingKey.privateKey);

  expect(await status(webhook(), `Bearer ${header}.${claims}.`)).toBe(401);
  expect(await status(webhook(), `Bearer ${hmac}`)).toBe(401);
  expect(await status(webhook(), `Bearer ${pss}`)).toBe(401);
});

test("both names of the default issuer are accepted", async () => {
  expect(await status(webhook(), await token({ issuer: "https://auth.live.veloquix.com" }))).toBe(200);
  expect(await status(webhook(), await token({ issuer: "https://auth.veloquix.com" }))).toBe(200);
});

test("another authority only trusts itself", async () => {
  const runner = createBotRunnerWith(
    { accountId: "1001", applicationId: "app-1", authority: "https://auth.example.test", logger: { warn: () => {} } },
    async (url) => {
      expect(url.href).toBe("https://auth.example.test/.well-known/jwks");
      return keysJson;
    },
  );

  expect(await status(runner, await token({ issuer: "https://auth.example.test" }))).toBe(200);
  expect(await status(runner, await token({ issuer: "https://auth.example.test/" }))).toBe(200);
  expect(await status(runner, await token())).toBe(401);
});

test("authorize replaces the fixed ids", async () => {
  const runner = webhook({
    accountId: undefined,
    applicationId: undefined,
    authorize: (accountId, applicationId) => accountId === "2002" && applicationId === "app-9",
  });

  expect(await status(runner, await token({ accountId: "2002", applicationId: "app-9" }))).toBe(200);
  expect(await status(runner, await token())).toBe(401);
});

test("an unreadable body is a bad request", async () => {
  const runner = webhook();
  const authorization = await token();

  for (const unreadable of ["{ nope", "", "null", new Uint8Array([0xff, 0xfe]), undefined]) {
    const result = await runner.handle({ authorization, body: unreadable }, bot);
    expect(result).toStrictEqual({ status: 400 });
  }
});

test("errors from the bot are not caught", async () => {
  const failing = () => {
    throw new RangeError("bot bug");
  };

  await expect(webhook().handle({ authorization: await token(), body: body() }, failing)).rejects.toThrow(RangeError);
});

test("refusals are logged without the token", async () => {
  const forged = await token({ key: otherKey.privateKey });
  await status(webhook(), forged);
  await status(webhook(), await token({ accountId: "2002" }));

  expect(warnings).toHaveLength(2);
  expect(warnings.join("\n")).not.toContain(forged.slice("Bearer ".length));
  expect(warnings[1]).toContain("2002");
});

test("missing configuration fails at startup", () => {
  expect(() => createBotRunner({})).toThrow(BotRunnerError);
  expect(() => createBotRunner({ accountId: "1", applicationId: " " })).toThrow(BotRunnerError);
  expect(() =>
    createBotRunner({ accountId: "1", applicationId: "2", authority: "http://plain.example.test" }),
  ).toThrow(BotRunnerError);
  expect(() => createBotRunner({ accountId: "1", applicationId: "2", authority: "not a url" })).toThrow(BotRunnerError);
  createBotRunner({ authorize: () => true });
});

test("fetch answers a Request with a Response", async () => {
  const handle = webhook().fetch(bot);
  const url = "https://bot.example.test/botrunner";

  const ok = await handle(new Request(url, { method: "POST", headers: { authorization: await token() }, body: body() }));
  expect(ok.status).toBe(200);
  expect(ok.headers.get("content-type")).toBe("application/json");
  expect(((await ok.json()) as WebhookResponse).actions[0]?.name).toBe("greeting");

  const refused = await handle(new Request(url, { method: "POST", body: body() }));
  expect(refused.status).toBe(401);
  expect(await refused.text()).toBe("");

  expect((await handle(new Request(url))).status).toBe(405);
});

test("node answers an http request", async () => {
  const failing = new BotRouter().otherwise(() => {
    throw new Error("bot bug");
  });
  const runner = webhook();
  const server = createServer((request, response) => {
    void runner.node(request.url === "/failing" ? failing : bot)(request, response);
  });
  await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", resolve));
  const base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;

  try {
    const authorization = await token();

    const ok = await fetch(`${base}/botrunner`, { method: "POST", headers: { authorization }, body: body() });
    expect(ok.status).toBe(200);
    expect(ok.headers.get("content-type")).toBe("application/json");
    expect(((await ok.json()) as WebhookResponse).actions[0]?.name).toBe("greeting");

    expect((await fetch(`${base}/botrunner`, { method: "POST", body: body() })).status).toBe(401);
    expect((await fetch(`${base}/botrunner`, { method: "POST", headers: { authorization }, body: "{" })).status).toBe(400);
    expect((await fetch(`${base}/botrunner`)).status).toBe(405);

    warnings = [];
    expect((await fetch(`${base}/failing`, { method: "POST", headers: { authorization }, body: body() })).status).toBe(500);
    expect(warnings).toHaveLength(1);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

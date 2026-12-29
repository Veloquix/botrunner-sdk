import { expect, test } from "vitest";
import {
  BotRunnerError,
  OutboundCallError,
  OutboundCalls,
  type OutboundCall,
  type OutboundCallsOptions,
} from "../src/index.js";
import { readJson } from "./fixtures.js";

// Starting a call from your own code: what is sent, what each answer becomes, and how the application's
// token is fetched and kept.
interface CallSpec {
  name: string;
  to: string;
  from: string;
  timeoutSeconds?: number;
  detectAnsweringMachine?: boolean;
  actionName?: string;
  body: object;
}

interface AnswerSpec {
  name: string;
  status: number;
  body: string;
  conversationId?: string;
  connectionId?: string;
  errorStatus?: number;
  errorContains?: string;
}

const fixture = readJson<{
  accountId: string;
  applicationId: string;
  clientId: string;
  clientSecret: string;
  tokenPath: string;
  tokenForm: Record<string, string>;
  path: string;
  calls: [CallSpec, ...CallSpec[]];
  answers: [AnswerSpec, ...AnswerSpec[]];
}>("outbound-calls.json");

const endpoint = "https://calls.example";
const authority = "https://auth.example";
const firstCall = callFrom(fixture.calls[0]);

interface Sent {
  url: string;
  authorization: string | null;
  contentType: string | null;
  body: string;
}

/** Stands in for Veloquix: issues numbered tokens and answers the call route with what the test set. */
class Veloquix {
  status = 202;
  body = fixture.answers[0].body;
  tokenStatus = 200;
  tokenBody: string | undefined;
  refuseFirstToken = false;
  unreachable = false;
  readonly calls: Sent[] = [];
  readonly tokenRequests: Sent[] = [];

  readonly fetch: typeof globalThis.fetch = (input, init) => {
    if (this.unreachable) {
      return Promise.reject(new TypeError("fetch failed"));
    }
    const headers = new Headers(init?.headers);
    const sent: Sent = {
      url: String(input),
      authorization: headers.get("Authorization"),
      contentType: headers.get("Content-Type"),
      body: typeof init?.body === "string" ? init.body : "",
    };
    expect(init?.method).toBe("POST");

    if (sent.url.startsWith(authority)) {
      this.tokenRequests.push(sent);
      const granted = { access_token: `token-${this.tokenRequests.length}`, expires_in: 3600 };
      return Promise.resolve(new Response(this.tokenBody ?? JSON.stringify(granted), { status: this.tokenStatus }));
    }

    this.calls.push(sent);
    if (this.refuseFirstToken && this.calls.length === 1) {
      return Promise.resolve(new Response("", { status: 401 }));
    }
    return Promise.resolve(new Response(this.body, { status: this.status }));
  };
}

function callsFor(veloquix: Veloquix, options: OutboundCallsOptions = {}): OutboundCalls {
  return new OutboundCalls({
    accountId: fixture.accountId,
    applicationId: fixture.applicationId,
    clientId: fixture.clientId,
    clientSecret: fixture.clientSecret,
    endpoint,
    authority,
    fetch: veloquix.fetch,
    ...options,
  });
}

function callFrom(spec: CallSpec): OutboundCall {
  return {
    to: spec.to,
    from: spec.from,
    timeoutSeconds: spec.timeoutSeconds,
    detectAnsweringMachine: spec.detectAnsweringMachine,
    actionName: spec.actionName,
  };
}

async function refusal(starting: Promise<unknown>): Promise<OutboundCallError> {
  const refused = await starting.then(
    () => undefined,
    (error: unknown) => error,
  );
  expect(refused).toBeInstanceOf(OutboundCallError);
  expect(refused).toBeInstanceOf(BotRunnerError);
  return refused as OutboundCallError;
}

test.each(fixture.calls)("a call is sent as the fixture says: $name", async (spec) => {
  const veloquix = new Veloquix();
  await callsFor(veloquix).start(callFrom(spec));

  expect(veloquix.calls).toHaveLength(1);
  const sent = veloquix.calls[0]!;
  expect(sent.url).toBe(endpoint + fixture.path);
  expect(sent.authorization).toBe("Bearer token-1");
  expect(sent.contentType).toBe("application/json");
  expect(JSON.parse(sent.body)).toStrictEqual(spec.body);
});

test.each(fixture.answers)("an answer becomes what the fixture says: $name", async (answer) => {
  const veloquix = new Veloquix();
  veloquix.status = answer.status;
  veloquix.body = answer.body;
  const starting = callsFor(veloquix).start(firstCall);

  if (answer.errorStatus === undefined) {
    expect(await starting).toStrictEqual({
      conversationId: answer.conversationId,
      connectionId: answer.connectionId,
    });
    return;
  }

  const refused = await refusal(starting);
  expect(refused.status).toBe(answer.errorStatus);
  expect(refused.message).toContain(answer.errorContains);
});

test("the token is asked for once, as the fixture says, and kept", async () => {
  const veloquix = new Veloquix();
  const calls = callsFor(veloquix);
  await calls.start(firstCall);
  await calls.start(firstCall);

  expect(veloquix.tokenRequests).toHaveLength(1);
  const asked = veloquix.tokenRequests[0]!;
  expect(asked.url).toBe(authority + fixture.tokenPath);
  expect(asked.contentType).toBe("application/x-www-form-urlencoded");
  expect(asked.authorization).toBeNull();
  expect(Object.fromEntries(new URLSearchParams(asked.body))).toStrictEqual(fixture.tokenForm);
  expect(veloquix.calls).toHaveLength(2);
});

test("a refused token is replaced once, then the call goes through", async () => {
  const veloquix = new Veloquix();
  veloquix.refuseFirstToken = true;
  const started = await callsFor(veloquix).start(firstCall);

  expect(started.conversationId).toBe(fixture.answers[0].conversationId);
  expect(veloquix.tokenRequests).toHaveLength(2);
  expect(veloquix.calls.map((call) => call.authorization)).toStrictEqual(["Bearer token-1", "Bearer token-2"]);
});

test("a token that is never accepted is an error, not a loop", async () => {
  const veloquix = new Veloquix();
  veloquix.status = 401;
  veloquix.body = "";
  const refused = await refusal(callsFor(veloquix).start(firstCall));

  expect(refused.status).toBe(401);
  expect(veloquix.calls).toHaveLength(2);
});

test("no token issued says why", async () => {
  const veloquix = new Veloquix();
  veloquix.tokenStatus = 400;
  veloquix.tokenBody = JSON.stringify({ error: "invalid_client", error_description: "Unknown client." });
  const refused = await refusal(callsFor(veloquix).start(firstCall));

  expect(refused.status).toBe(400);
  expect(refused.message).toContain("Unknown client.");
  expect(veloquix.calls).toHaveLength(0);
});

test("a token provider replaces the client id and secret", async () => {
  const veloquix = new Veloquix();
  const calls = callsFor(veloquix, { clientId: undefined, clientSecret: undefined, tokenProvider: () => "my-token" });
  await calls.start(firstCall);

  expect(veloquix.tokenRequests).toHaveLength(0);
  expect(veloquix.calls.map((call) => call.authorization)).toStrictEqual(["Bearer my-token"]);
});

test("Veloquix out of reach is an error without a status", async () => {
  const veloquix = new Veloquix();
  veloquix.unreachable = true;
  const refused = await refusal(callsFor(veloquix).start(firstCall));

  expect(refused.status).toBeUndefined();
  expect(refused.message).toContain(`could not be reached at ${authority}`);
  expect(refused.cause).toBeInstanceOf(TypeError);
});

test("calls and tokens go to Veloquix unless the options say otherwise", async () => {
  const asked: string[] = [];
  const calls = new OutboundCalls({
    accountId: fixture.accountId,
    applicationId: fixture.applicationId,
    clientId: fixture.clientId,
    clientSecret: fixture.clientSecret,
    fetch: (input) => {
      asked.push(String(input));
      const body = asked.length === 1 ? JSON.stringify({ access_token: "token-1" }) : fixture.answers[0].body;
      return Promise.resolve(new Response(body, { status: asked.length === 1 ? 200 : 202 }));
    },
  });
  await calls.start(firstCall);

  expect(asked).toStrictEqual([
    "https://auth.veloquix.com" + fixture.tokenPath,
    "https://omni-ingress.live.veloquix.com" + fixture.path,
  ]);
});

test("what is missing is said before anything is sent", () => {
  expect(() => new OutboundCalls({ clientId: "a", clientSecret: "b" })).toThrow(OutboundCallError);
  expect(() => new OutboundCalls({ accountId: "7", applicationId: "x" })).toThrow(OutboundCallError);
});

test("a call without both numbers is never sent", async () => {
  const veloquix = new Veloquix();
  await refusal(callsFor(veloquix).start({ to: "+12145550100", from: "" }));

  expect(veloquix.calls).toHaveLength(0);
  expect(veloquix.tokenRequests).toHaveLength(0);
});

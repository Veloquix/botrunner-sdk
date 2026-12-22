import { readFileSync } from "node:fs";
import { expect, test } from "vitest";
import { veloquixAuthority } from "../src/internal/signingCertificate.js";
import { TokenValidator } from "../src/internal/tokenValidator.js";
import { readJson } from "./fixtures.js";

// Which tokens are accepted, and on what evidence.
const fixture = readJson<{
  authority: string;
  keys: object;
  cases: { name: string; accepted: boolean; mayFetchKeys: boolean; token: string }[];
}>("tokens.json");

test.each(fixture.cases)("$name", async ({ accepted, mayFetchKeys, token }) => {
  let fetches = 0;
  const validator = new TokenValidator(
    { accountId: "1001", applicationId: "app-1" },
    { warn: () => undefined },
    () => {
      fetches++;
      return Promise.resolve(JSON.stringify(fixture.keys));
    },
    fixture.authority,
  );

  expect((await validator.validate(`Bearer ${token}`)) !== undefined).toBe(accepted);
  expect(fetches > 0).toBe(mayFetchKeys);
});

test("the SDK ships the authority in the spec", () => {
  expect(veloquixAuthority).toBe(readFileSync(new URL("../../../../spec/ca.crt", import.meta.url), "utf8"));
});

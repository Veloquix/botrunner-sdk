import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { expect } from "vitest";

// The shared fixtures in spec/fixtures that every language's SDK is tested against.
const root = new URL("../../../../spec/fixtures/", import.meta.url);

export function read(name: string): string {
  return readFileSync(fileURLToPath(new URL(name, root)), "utf8");
}

export function readJson<T = unknown>(name: string): T {
  return JSON.parse(read(name)) as T;
}

/** Compares a response with its fixture as JSON, ignoring formatting and property order. */
export function expectMatches(name: string, actualJson: string): void {
  expect(JSON.parse(actualJson)).toStrictEqual(readJson(name));
}

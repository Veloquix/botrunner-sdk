import { WellKnown } from "./wellKnown.js";
import { readEnum } from "./enums.js";

// A timestamp that was not sent reads as the start of year 1.
const unsetDate = new Date(Date.UTC(2000, 0, 1));
unsetDate.setUTCFullYear(1);

/**
 * Reads the members of a JSON object leniently: names match without regard to case, and a missing
 * or mistyped member falls back to a default.
 */
export class Reader {
  readonly #members = new Map<string, unknown>();

  constructor(value: unknown) {
    if (isObject(value)) {
      for (const [name, member] of Object.entries(value)) {
        this.#members.set(name.toLowerCase(), member);
      }
    }
  }

  static of(value: unknown): Reader | undefined {
    return isObject(value) ? new Reader(value) : undefined;
  }

  value(name: string): unknown {
    return this.#members.get(name.toLowerCase()) ?? undefined;
  }

  string(name: string): string | undefined {
    const value = this.value(name);
    return typeof value === "string" ? value : undefined;
  }

  boolean(name: string): boolean {
    return this.value(name) === true;
  }

  number(name: string): number {
    const value = this.value(name);
    return typeof value === "number" ? value : 0;
  }

  /** An id, or the all-zero id when it is missing. */
  id(name: string): string {
    return this.string(name) ?? WellKnown.emptyId;
  }

  date(name: string): Date {
    return this.optionalDate(name) ?? new Date(unsetDate);
  }

  optionalDate(name: string): Date | undefined {
    const text = this.string(name);
    const date = text === undefined ? undefined : new Date(text);
    return date && !Number.isNaN(date.getTime()) ? date : undefined;
  }

  enum<T extends string>(name: string, members: readonly T[]): T | "Unknown" {
    return readEnum(members, this.value(name));
  }

  optionalEnum<T extends string>(name: string, members: readonly T[]): T | "Unknown" | undefined {
    return this.value(name) === undefined ? undefined : readEnum(members, this.value(name));
  }

  enums<T extends string>(name: string, members: readonly T[]): (T | "Unknown")[] {
    return this.array(name).map((value) => readEnum(members, value));
  }

  strings(name: string): string[] {
    return this.array(name).filter((value): value is string => typeof value === "string");
  }

  /** A JSON object of text values, as a plain record. */
  record(name: string): Record<string, string> {
    const value = this.value(name);
    const record: Record<string, string> = {};
    if (isObject(value)) {
      for (const [key, member] of Object.entries(value)) {
        if (typeof member === "string") {
          record[key] = member;
        }
      }
    }

    return record;
  }

  object(name: string): Reader | undefined {
    return Reader.of(this.value(name));
  }

  objects(name: string): Reader[] {
    return this.array(name).flatMap((value) => Reader.of(value) ?? []);
  }

  entries(name: string): [string, unknown][] {
    const value = this.value(name);
    return isObject(value) ? Object.entries(value) : [];
  }

  private array(name: string): unknown[] {
    const value = this.value(name);
    return Array.isArray(value) ? value : [];
  }
}

export function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

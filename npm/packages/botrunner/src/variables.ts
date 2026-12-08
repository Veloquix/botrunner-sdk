/** A variable as BotRunner sends and receives it. */
interface WireVariable {
  value: string;
  isSensitive: boolean;
  availableToAgent: boolean;
}

/** The flags that can be set along with a variable's value. */
export interface VariableOptions {
  /** Keeps the value out of transcripts and logs. */
  sensitive?: boolean | undefined;
  /** Shows the value to a human agent the conversation is handed to (never when sensitive). */
  shareWithAgent?: boolean | undefined;
}

/** Anything a variable can be set to; `null` and `undefined` remove the variable. */
export type VariableValue = string | number | boolean | bigint | object | null | undefined;

const numberPattern = /^[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?$/;

/**
 * The conversation's variables: named text values that BotRunner keeps for the life of the conversation
 * and hands back on every event. Read and write them freely; the SDK works out what changed and
 * reports it with your response.
 */
export class Variables implements Iterable<[name: string, value: string]> {
  readonly #original = new Map<string, WireVariable>();
  readonly #current = new Map<string, WireVariable>();

  /** @internal */
  constructor(original: ReadonlyMap<string, WireVariable> = new Map()) {
    for (const [name, variable] of original) {
      this.#original.set(name, { ...variable });
      this.#current.set(name, { ...variable });
    }
  }

  /** How many variables are set. */
  get size(): number {
    return this.#current.size;
  }

  /** The names of the variables that are set. */
  get names(): string[] {
    return [...this.#current.keys()];
  }

  /** Whether the variable is set. */
  has(name: string): boolean {
    return this.#current.has(name);
  }

  /** Gets a value, or `fallback` (`undefined` unless given) when it is not set. */
  get(name: string): string | undefined;
  get(name: string, fallback: string): string;
  get(name: string, fallback?: string): string | undefined {
    return this.#current.get(name)?.value ?? fallback;
  }

  /**
   * Gets a value as a number, or `fallback` (`undefined` unless given) when it is not set or is not
   * a number.
   */
  getNumber(name: string): number | undefined;
  getNumber(name: string, fallback: number): number;
  getNumber(name: string, fallback?: number): number | undefined {
    const text = this.get(name)?.trim();
    return text !== undefined && numberPattern.test(text) ? Number(text) : fallback;
  }

  /**
   * Gets a value as a boolean, or `fallback` (`undefined` unless given) when it is not set or is
   * neither `true` nor `false`.
   */
  getBoolean(name: string): boolean | undefined;
  getBoolean(name: string, fallback: boolean): boolean;
  getBoolean(name: string, fallback?: boolean): boolean | undefined {
    const text = this.get(name)?.trim().toLowerCase();
    return text === "true" ? true : text === "false" ? false : fallback;
  }

  /**
   * Gets a value that was stored as JSON, such as an object or array passed to {@link Variables.set}.
   * Returns `undefined` when it is not set or is not JSON. The shape is not checked against `T`.
   */
  getJson<T = unknown>(name: string): T | undefined {
    const text = this.get(name);
    if (text === undefined) {
      return undefined;
    }

    try {
      return JSON.parse(text) as T;
    } catch {
      return undefined;
    }
  }

  /**
   * Sets a value; `null` or `undefined` removes the variable. Strings are stored as they are, numbers
   * and booleans as plain text (`3`, `1.5`, `true`), anything else as JSON.
   *
   * Without `options` an existing variable keeps its flags. With `options` the flags are replaced:
   * `sensitive` keeps the value out of transcripts and logs, `shareWithAgent` shows it to a human
   * agent the conversation is handed to (never when sensitive), and a flag left out is turned off.
   */
  set(name: string, value: VariableValue, options?: VariableOptions): this {
    const text = toText(value);
    if (text === undefined) {
      this.#current.delete(name);
      return this;
    }

    const existing = this.#current.get(name);
    if (options) {
      this.#current.set(name, {
        value: text,
        isSensitive: options.sensitive ?? false,
        availableToAgent: options.shareWithAgent ?? false,
      });
    } else if (existing) {
      existing.value = text;
    } else {
      this.#current.set(name, { value: text, isSensitive: false, availableToAgent: false });
    }

    return this;
  }

  /** Removes a variable and reports whether it was set. */
  delete(name: string): boolean {
    return this.#current.delete(name);
  }

  /** Whether the variable is set and marked sensitive. */
  isSensitive(name: string): boolean {
    return this.#current.get(name)?.isSensitive ?? false;
  }

  /** Whether the variable is set and shown to a human agent on handoff. */
  isSharedWithAgent(name: string): boolean {
    return this.#current.get(name)?.availableToAgent ?? false;
  }

  /** Iterates the variables as `[name, value]` pairs. */
  *[Symbol.iterator](): IterableIterator<[name: string, value: string]> {
    for (const [name, variable] of [...this.#current]) {
      yield [name, variable.value];
    }
  }

  /** @internal The names of the variables removed this turn. */
  removedNames(): string[] {
    return [...this.#original.keys()].filter((name) => !this.#current.has(name));
  }

  /** @internal The variables added or changed this turn. */
  changed(): Record<string, WireVariable> {
    const changed: Record<string, WireVariable> = {};
    for (const [name, variable] of this.#current) {
      const before = this.#original.get(name);
      if (
        !before ||
        before.value !== variable.value ||
        before.isSensitive !== variable.isSensitive ||
        before.availableToAgent !== variable.availableToAgent
      ) {
        changed[name] = { ...variable };
      }
    }

    return changed;
  }
}

function toText(value: VariableValue): string | undefined {
  switch (typeof value) {
    case "string":
      return value;
    case "number":
    case "bigint":
    case "boolean":
      return String(value);
    case "undefined":
      return undefined;
    default:
      return value === null ? undefined : JSON.stringify(value);
  }
}

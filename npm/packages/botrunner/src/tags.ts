/**
 * The conversation's tags: short labels for reporting and searching, such as "billing" or "escalated".
 * Add and remove them freely; the SDK reports what changed with your response.
 */
export class Tags implements Iterable<string> {
  readonly #original: readonly string[];
  readonly #current: string[];

  /** @internal */
  constructor(original: readonly string[] = []) {
    this.#original = [...original];
    this.#current = [...new Set(original)];
  }

  /** How many tags the conversation has. */
  get size(): number {
    return this.#current.length;
  }

  /** Whether the conversation has the tag. */
  has(tag: string): boolean {
    return this.#current.includes(tag);
  }

  /** Adds a tag; adding one that is already there does nothing. */
  add(tag: string): this {
    if (tag.trim() !== "" && !this.#current.includes(tag)) {
      this.#current.push(tag);
    }

    return this;
  }

  /** Removes a tag and reports whether it was there. */
  delete(tag: string): boolean {
    const index = this.#current.indexOf(tag);
    if (index < 0) {
      return false;
    }

    this.#current.splice(index, 1);
    return true;
  }

  /** Iterates the tags in the order they were added. */
  [Symbol.iterator](): IterableIterator<string> {
    return [...this.#current][Symbol.iterator]();
  }

  /** @internal The tags added this turn. */
  added(): string[] {
    return this.#current.filter((tag) => !this.#original.includes(tag));
  }

  /** @internal The tags removed this turn. Every copy of a removed tag is named so none is left behind. */
  removed(): string[] {
    return this.#original.filter((tag) => !this.#current.includes(tag));
  }
}

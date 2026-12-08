import { BotRunnerError } from "./errors.js";

/**
 * How confidently a run of digits could be read as a date.
 *
 * - `Resolved`: exactly one date fits.
 * - `Indeterminate`: two dates fit; ask the person which one they meant.
 * - `Unparseable`: no date fits.
 */
export type DateParseResult = "Resolved" | "Indeterminate" | "Unparseable";

/** The outcome of {@link DateParsing.fromDigits}. Dates are ISO strings such as `1984-03-22`. */
export interface DateParseOutput {
  /** How the digits could be read. */
  result: DateParseResult;
  /** The date when resolved, or the first reading when indeterminate. */
  date?: string;
  /** The second reading when indeterminate. */
  alternate?: string;
}

/** The range of dates {@link DateParsing.fromDigits} accepts, as ISO strings such as `2026-01-31`. */
export interface DateParseOptions {
  /** The earliest date allowed; defaults to 120 years before `latest`. */
  earliest?: string | undefined;
  /** The latest date allowed; defaults to today. */
  latest?: string | undefined;
}

interface Day {
  year: number;
  month: number;
  day: number;
}

type Split = readonly [month: number, day: number, year: number];

/**
 * Speech recognition tends to drop the separators out of a spoken date ("3/22/84" arrives as "32284").
 * This turns the bare digits back into a date, in US order (month, day, year).
 */
export const DateParsing = {
  /**
   * Reads a digits-only date such as `32284` or `03221984`. Whitespace is ignored; any other
   * non-digit makes the text unparseable. Every reading must be a real date between
   * `options.earliest` and `options.latest`, which default to the last 120 years up to today (suited
   * to a date of birth). A two-digit year becomes the latest year ending in those digits that does
   * not pass `latest`.
   */
  fromDigits(text: string, options: DateParseOptions = {}): DateParseOutput {
    const digits = (text ?? "").replace(/\s/g, "");
    if (!/^[0-9]+$/.test(digits)) {
      return { result: "Unparseable" };
    }

    const max = options.latest === undefined ? today() : parse(options.latest, "latest");
    const min = options.earliest === undefined ? yearsBefore(max, 120) : parse(options.earliest, "earliest");

    const readings: Day[] = [];
    for (const split of splits(digits.length)) {
      const reading = read(digits, split, min, max);
      if (reading && !readings.some((other) => order(other) === order(reading))) {
        readings.push(reading);
      }
    }

    readings.sort((a, b) => a.month - b.month);
    const [first, second] = readings;

    if (first && readings.length === 1) {
      return { result: "Resolved", date: format(first) };
    }

    if (first && second && readings.length === 2) {
      return { result: "Indeterminate", date: format(first), alternate: format(second) };
    }

    return { result: "Unparseable" };
  },
} as const;

function splits(length: number): Split[] {
  switch (length) {
    case 4:
      return [[1, 1, 2]];
    case 5:
      return [
        [1, 2, 2],
        [2, 1, 2],
      ];
    case 6:
      return [
        [2, 2, 2],
        [1, 1, 4],
      ];
    case 7:
      return [
        [1, 2, 4],
        [2, 1, 4],
      ];
    case 8:
      return [[2, 2, 4]];
    default:
      return [];
  }
}

function read(digits: string, [monthLength, dayLength, yearLength]: Split, min: Day, max: Day): Day | undefined {
  const month = Number(digits.slice(0, monthLength));
  const day = Number(digits.slice(monthLength, monthLength + dayLength));
  const year = Number(digits.slice(monthLength + dayLength, monthLength + dayLength + yearLength));

  if (yearLength === 4) {
    return inRange(build(year, month, day), min, max);
  }

  // Two-digit year: this century's, unless that lands past the latest allowed date.
  const century = Math.floor(max.year / 100) * 100;
  let date = build(century + year, month, day);
  if (date && order(date) > order(max)) {
    date = build(century - 100 + year, month, day);
  }

  return inRange(date, min, max);
}

function build(year: number, month: number, day: number): Day | undefined {
  return year >= 1 && year <= 9999 && month >= 1 && month <= 12 && day >= 1 && day <= daysInMonth(year, month)
    ? { year, month, day }
    : undefined;
}

function inRange(date: Day | undefined, min: Day, max: Day): Day | undefined {
  return date && order(date) >= order(min) && order(date) <= order(max) ? date : undefined;
}

function daysInMonth(year: number, month: number): number {
  const leap = (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;
  return [31, leap ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][month - 1] ?? 0;
}

/** A number that sorts days chronologically. */
function order(date: Day): number {
  return date.year * 10000 + date.month * 100 + date.day;
}

function today(): Day {
  const now = new Date();
  return { year: now.getFullYear(), month: now.getMonth() + 1, day: now.getDate() };
}

function yearsBefore(date: Day, years: number): Day {
  const year = Math.max(1, date.year - years);
  return { year, month: date.month, day: Math.min(date.day, daysInMonth(year, date.month)) };
}

function parse(text: string, what: string): Day {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(text);
  const date = match ? build(Number(match[1]), Number(match[2]), Number(match[3])) : undefined;
  if (!date) {
    throw new BotRunnerError(`The ${what} date '${text}' is not a date in the form 2026-01-31.`);
  }

  return date;
}

function format(date: Day): string {
  const pad = (value: number, length: number) => String(value).padStart(length, "0");
  return `${pad(date.year, 4)}-${pad(date.month, 2)}-${pad(date.day, 2)}`;
}

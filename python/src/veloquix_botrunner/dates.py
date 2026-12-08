"""Turns the bare digits of a spoken date back into a date."""

from __future__ import annotations

import calendar
import datetime
from dataclasses import dataclass
from enum import StrEnum


class DateParseResult(StrEnum):
    """How confidently a run of digits could be read as a date.

    ``RESOLVED`` means exactly one date fits, ``INDETERMINATE`` that two dates fit (ask the person which
    one they meant), and ``UNPARSEABLE`` that no date fits.
    """

    RESOLVED = "Resolved"
    INDETERMINATE = "Indeterminate"
    UNPARSEABLE = "Unparseable"


@dataclass(frozen=True, slots=True, kw_only=True)
class DateParseOutput:
    """The outcome of :func:`date_from_digits`.

    ``date`` is the date when resolved, or the first reading when indeterminate; ``alternate`` is the
    second reading when indeterminate.
    """

    result: DateParseResult
    date: datetime.date | None = None
    alternate: datetime.date | None = None


# Digits taken by the month, the day and the year for each length of input.
_SPLITS: dict[int, list[tuple[int, int, int]]] = {
    4: [(1, 1, 2)],
    5: [(1, 2, 2), (2, 1, 2)],
    6: [(2, 2, 2), (1, 1, 4)],
    7: [(1, 2, 4), (2, 1, 4)],
    8: [(2, 2, 4)],
}


def date_from_digits(
    text: str, *, earliest: datetime.date | None = None, latest: datetime.date | None = None
) -> DateParseOutput:
    """Read a digits-only date such as ``32284`` or ``03221984``, in US order (month, day, year).

    Speech recognition tends to drop the separators out of a spoken date ("3/22/84" arrives as "32284").
    Whitespace is ignored; any other non-digit makes the text unparseable. Every reading must be a real
    date between ``earliest`` and ``latest``, which default to the last 120 years up to today (suited to a
    date of birth). A two-digit year becomes the latest year ending in those digits that does not pass
    ``latest``.
    """
    digits = "".join((text or "").split())
    if not digits or not (digits.isascii() and digits.isdigit()):
        return _UNPARSEABLE

    newest = latest or datetime.date.today()
    oldest = earliest or _years_before(newest, 120)

    readings: list[datetime.date] = []
    for split in _SPLITS.get(len(digits), []):
        reading = _read(digits, split, oldest, newest)
        if reading is not None and reading not in readings:
            readings.append(reading)
    readings.sort(key=lambda reading: reading.month)

    if len(readings) == 1:
        return DateParseOutput(result=DateParseResult.RESOLVED, date=readings[0])
    if len(readings) == 2:
        return DateParseOutput(result=DateParseResult.INDETERMINATE, date=readings[0], alternate=readings[1])
    return _UNPARSEABLE


_UNPARSEABLE = DateParseOutput(result=DateParseResult.UNPARSEABLE)


def _read(
    digits: str, split: tuple[int, int, int], oldest: datetime.date, newest: datetime.date
) -> datetime.date | None:
    month_digits, day_digits, year_digits = split
    month = int(digits[:month_digits])
    day = int(digits[month_digits : month_digits + day_digits])
    year = int(digits[month_digits + day_digits :])

    if year_digits == 4:
        return _in_range(_build(year, month, day), oldest, newest)

    # Two-digit year: this century's, unless that lands past the latest allowed date.
    century = newest.year // 100 * 100
    reading = _build(century + year, month, day)
    if reading is not None and reading > newest:
        reading = _build(century - 100 + year, month, day)

    return _in_range(reading, oldest, newest)


def _build(year: int, month: int, day: int) -> datetime.date | None:
    if 1 <= year <= 9999 and 1 <= month <= 12 and 1 <= day <= calendar.monthrange(year, month)[1]:
        return datetime.date(year, month, day)
    return None


def _in_range(
    reading: datetime.date | None, oldest: datetime.date, newest: datetime.date
) -> datetime.date | None:
    return reading if reading is not None and oldest <= reading <= newest else None


def _years_before(day: datetime.date, years: int) -> datetime.date:
    year = max(day.year - years, 1)
    return datetime.date(year, day.month, min(day.day, calendar.monthrange(year, day.month)[1]))

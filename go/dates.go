package botrunner

import (
	"fmt"
	"slices"
	"strconv"
	"strings"
	"time"
	"unicode"
)

// Date is a calendar date without a time or a time zone. The zero value means "no date".
type Date struct {
	Year  int
	Month time.Month
	Day   int
}

// DateOf returns the calendar date of t in t's own location.
func DateOf(t time.Time) Date {
	year, month, day := t.Date()
	return Date{Year: year, Month: month, Day: day}
}

// IsZero reports whether the date is the zero value.
func (d Date) IsZero() bool { return d == Date{} }

// String returns the date as yyyy-MM-dd.
func (d Date) String() string { return fmt.Sprintf("%04d-%02d-%02d", d.Year, int(d.Month), d.Day) }

func (d Date) after(other Date) bool {
	if d.Year != other.Year {
		return d.Year > other.Year
	}
	if d.Month != other.Month {
		return d.Month > other.Month
	}
	return d.Day > other.Day
}

// TimeOfDay is a time of day without a date or a time zone.
type TimeOfDay struct {
	Hour   int
	Minute int
	Second int
}

// String returns the time as HH:mm:ss.
func (t TimeOfDay) String() string { return fmt.Sprintf("%02d:%02d:%02d", t.Hour, t.Minute, t.Second) }

// DateParseResult is how confidently a run of digits could be read as a date.
type DateParseResult string

// The possible results of reading digits as a date.
const (
	// DateResolved means exactly one date fits.
	DateResolved DateParseResult = "Resolved"
	// DateIndeterminate means two dates fit; ask the person which one they meant.
	DateIndeterminate DateParseResult = "Indeterminate"
	// DateUnparseable means no date fits.
	DateUnparseable DateParseResult = "Unparseable"
)

// DateParseOutput is the outcome of [ParseDateDigits].
type DateParseOutput struct {
	Result DateParseResult
	// Date is the date when resolved, or the first reading when indeterminate.
	Date Date
	// Alternate is the second reading when indeterminate.
	Alternate Date
}

// ParseDateDigits reads a digits-only date such as "32284" or "03221984", in US order (month,
// day, year). Speech recognition tends to drop the separators out of a spoken date ("3/22/84"
// arrives as "32284"); this turns the bare digits back into a date. The date must fall within
// the last 120 years up to today, which suits a date of birth; use [ParseDateDigitsBetween]
// for another range.
func ParseDateDigits(text string) DateParseOutput {
	return ParseDateDigitsBetween(text, Date{}, Date{})
}

// ParseDateDigitsBetween is [ParseDateDigits] with a range of your own. Whitespace is ignored;
// any other non-digit makes the text unparseable. Every reading must be a real date between
// earliest and latest; a zero latest means today and a zero earliest means 120 years before
// latest. A two-digit year becomes the latest year ending in those digits that does not pass
// latest.
func ParseDateDigitsBetween(text string, earliest, latest Date) DateParseOutput {
	unparseable := DateParseOutput{Result: DateUnparseable}

	digits := strings.Map(func(r rune) rune {
		if unicode.IsSpace(r) {
			return -1
		}
		return r
	}, text)
	if digits == "" || strings.ContainsFunc(digits, func(r rune) bool { return r < '0' || r > '9' }) {
		return unparseable
	}

	if latest.IsZero() {
		latest = DateOf(time.Now())
	}
	if earliest.IsZero() {
		earliest = Date{Year: latest.Year - 120, Month: latest.Month, Day: latest.Day}
		if earliest.Day > daysIn(earliest.Year, earliest.Month) {
			earliest.Day = daysIn(earliest.Year, earliest.Month)
		}
	}

	var readings []Date
	for _, split := range dateSplits[len(digits)] {
		if date, ok := readDate(digits, split, earliest, latest); ok && !slices.Contains(readings, date) {
			readings = append(readings, date)
		}
	}
	slices.SortStableFunc(readings, func(a, b Date) int { return int(a.Month) - int(b.Month) })

	switch len(readings) {
	case 1:
		return DateParseOutput{Result: DateResolved, Date: readings[0]}
	case 2:
		return DateParseOutput{Result: DateIndeterminate, Date: readings[0], Alternate: readings[1]}
	}
	return unparseable
}

// dateSplit says how many digits the month, day and year take.
type dateSplit struct{ month, day, year int }

// dateSplits lists the ways a run of digits of each length can be divided.
var dateSplits = map[int][]dateSplit{
	4: {{1, 1, 2}},
	5: {{1, 2, 2}, {2, 1, 2}},
	6: {{2, 2, 2}, {1, 1, 4}},
	7: {{1, 2, 4}, {2, 1, 4}},
	8: {{2, 2, 4}},
}

func readDate(digits string, split dateSplit, earliest, latest Date) (Date, bool) {
	month, _ := strconv.Atoi(digits[:split.month])
	day, _ := strconv.Atoi(digits[split.month : split.month+split.day])
	year, _ := strconv.Atoi(digits[split.month+split.day:])

	if split.year == 4 {
		date, ok := buildDate(year, month, day)
		return date, ok && inRange(date, earliest, latest)
	}

	// Two-digit year: this century's, unless that lands past the latest allowed date.
	century := latest.Year / 100 * 100
	date, ok := buildDate(century+year, month, day)
	if ok && date.after(latest) {
		date, ok = buildDate(century-100+year, month, day)
	}
	return date, ok && inRange(date, earliest, latest)
}

func buildDate(year, month, day int) (Date, bool) {
	if year < 1 || year > 9999 || month < 1 || month > 12 || day < 1 || day > daysIn(year, time.Month(month)) {
		return Date{}, false
	}
	return Date{Year: year, Month: time.Month(month), Day: day}, true
}

func inRange(date, earliest, latest Date) bool {
	return !earliest.after(date) && !date.after(latest)
}

func daysIn(year int, month time.Month) int {
	return time.Date(year, month+1, 0, 0, 0, 0, 0, time.UTC).Day()
}

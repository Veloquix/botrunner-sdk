package com.veloquix.botrunner;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Speech recognition tends to drop the separators out of a spoken date ("3/22/84" arrives as "32284").
 * This turns the bare digits back into a date, in US order (month, day, year).
 */
public final class DateParsing {
    private static final DateParseOutput UNPARSEABLE = new DateParseOutput(DateParseResult.UNPARSEABLE, null, null);

    private DateParsing() {
    }

    /**
     * Reads a digits-only date such as {@code 32284} or {@code 03221984}, accepting any real date in the
     * last 120 years up to today (suited to a date of birth).
     */
    public static DateParseOutput fromDigits(String text) {
        return fromDigits(text, null, null);
    }

    /**
     * Reads a digits-only date such as {@code 32284} or {@code 03221984}. Whitespace is ignored; any other
     * non-digit makes the text unparseable. Every reading must be a real date between {@code earliest} and
     * {@code latest}; a null {@code latest} means today and a null {@code earliest} means 120 years before
     * that. A two-digit year becomes the latest year ending in those digits that does not pass
     * {@code latest}.
     */
    public static DateParseOutput fromDigits(String text, LocalDate earliest, LocalDate latest) {
        if (text == null) {
            return UNPARSEABLE;
        }

        StringBuilder kept = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                continue;
            }

            if (c < '0' || c > '9') {
                return UNPARSEABLE;
            }

            kept.append(c);
        }

        String digits = kept.toString();
        LocalDate max = latest != null ? latest : LocalDate.now();
        LocalDate min = earliest != null ? earliest : max.minusYears(120);

        List<LocalDate> readings = splits(digits.length()).stream()
                .map(split -> read(digits, split, min, max))
                .filter(Objects::nonNull)
                .distinct()
                .sorted(Comparator.comparingInt(LocalDate::getMonthValue))
                .toList();

        return switch (readings.size()) {
            case 1 -> new DateParseOutput(DateParseResult.RESOLVED, readings.get(0), null);
            case 2 -> new DateParseOutput(DateParseResult.INDETERMINATE, readings.get(0), readings.get(1));
            default -> UNPARSEABLE;
        };
    }

    private static List<Split> splits(int length) {
        return switch (length) {
            case 4 -> List.of(new Split(1, 1, 2));
            case 5 -> List.of(new Split(1, 2, 2), new Split(2, 1, 2));
            case 6 -> List.of(new Split(2, 2, 2), new Split(1, 1, 4));
            case 7 -> List.of(new Split(1, 2, 4), new Split(2, 1, 4));
            case 8 -> List.of(new Split(2, 2, 4));
            default -> List.of();
        };
    }

    private static LocalDate read(String digits, Split split, LocalDate min, LocalDate max) {
        int month = Integer.parseInt(digits.substring(0, split.month()));
        int day = Integer.parseInt(digits.substring(split.month(), split.month() + split.day()));
        int year = Integer.parseInt(digits.substring(split.month() + split.day()));

        if (split.year() == 4) {
            return inRange(build(year, month, day), min, max);
        }

        // Two-digit year: this century's, unless that lands past the latest allowed date.
        int century = max.getYear() / 100 * 100;
        LocalDate date = build(century + year, month, day);
        if (date != null && date.isAfter(max)) {
            date = build(century - 100 + year, month, day);
        }

        return inRange(date, min, max);
    }

    private static LocalDate build(int year, int month, int day) {
        boolean real = year >= 1 && year <= 9999 && month >= 1 && month <= 12
                && day >= 1 && day <= YearMonth.of(year, month).lengthOfMonth();
        return real ? LocalDate.of(year, month, day) : null;
    }

    private static LocalDate inRange(LocalDate date, LocalDate min, LocalDate max) {
        return date != null && !date.isBefore(min) && !date.isAfter(max) ? date : null;
    }

    private record Split(int month, int day, int year) {
    }
}

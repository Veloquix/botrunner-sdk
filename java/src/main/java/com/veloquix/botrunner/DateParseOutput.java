package com.veloquix.botrunner;

import java.time.LocalDate;

/**
 * The outcome of {@link DateParsing#fromDigits(String)}. {@code date} is the date when resolved, or
 * the first reading when indeterminate; {@code alternate} is the second reading when indeterminate.
 * Both are null otherwise.
 */
public record DateParseOutput(DateParseResult result, LocalDate date, LocalDate alternate) {
}

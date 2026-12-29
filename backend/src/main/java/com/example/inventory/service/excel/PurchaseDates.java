package com.example.inventory.service.excel;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Parses the purchase dates of one file. The column is text, and 03/04/2024 alone can be March or April. The other
 * dates of the same file usually settle it (25/04/2024 can only be day first); if they do not, the configured order
 * is used and {@link #notice()} says so.
 */
class PurchaseDates {

	static final String EXPECTED = "Use a date such as 2024-03-25.";

	private static final Pattern YEAR_FIRST = Pattern.compile("(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})");

	private static final Pattern YEAR_LAST = Pattern.compile("(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4})");

	private static final List<DateTimeFormatter> WITH_MONTH_NAME = Stream
		.of("d MMM uuuu", "d-MMM-uuuu", "d MMMM uuuu", "MMM d, uuuu", "MMMM d, uuuu")
		.map(pattern -> new DateTimeFormatterBuilder().parseCaseInsensitive()
			.appendPattern(pattern)
			.toFormatter(Locale.ENGLISH)
			.withResolverStyle(ResolverStyle.STRICT))
		.toList();

	private final DateOrder order;

	private final String notice;

	PurchaseDates(List<String> allDates, DateOrder fallback) {
		boolean dayFirst = false;
		boolean monthFirst = false;
		boolean ambiguous = false;
		for (String text : allDates) {
			Matcher matcher = YEAR_LAST.matcher(text);
			if (matcher.matches()) {
				int first = Integer.parseInt(matcher.group(1));
				int second = Integer.parseInt(matcher.group(2));
				dayFirst |= first > 12 && second <= 12;
				monthFirst |= second > 12 && first <= 12;
				ambiguous |= first <= 12 && second <= 12 && first != second;
			}
		}
		if (dayFirst != monthFirst) {
			this.order = dayFirst ? DateOrder.DAY_FIRST : DateOrder.MONTH_FIRST;
			this.notice = null;
		}
		else {
			this.order = fallback;
			if (dayFirst) {
				this.notice = "The file mixes day/month/year and month/day/year dates. They were read as %s."
					.formatted(fallback.label);
			}
			else {
				this.notice = ambiguous ? "Dates such as 03/04/2024 were read as %s.".formatted(fallback.label) : null;
			}
		}
	}

	Optional<String> notice() {
		return Optional.ofNullable(this.notice);
	}

	Optional<LocalDate> parse(String text) {
		try {
			Matcher yearFirst = YEAR_FIRST.matcher(text);
			if (yearFirst.matches()) {
				return Optional.of(date(yearFirst.group(1), yearFirst.group(2), yearFirst.group(3)));
			}
			Matcher yearLast = YEAR_LAST.matcher(text);
			if (yearLast.matches()) {
				return Optional.of(this.order == DateOrder.DAY_FIRST
						? date(yearLast.group(3), yearLast.group(2), yearLast.group(1))
						: date(yearLast.group(3), yearLast.group(1), yearLast.group(2)));
			}
		}
		catch (DateTimeException ex) {
			return Optional.empty();
		}
		for (DateTimeFormatter format : WITH_MONTH_NAME) {
			try {
				return Optional.of(LocalDate.parse(text, format));
			}
			catch (DateTimeException ex) {
				// Try the next format.
			}
		}
		return Optional.empty();
	}

	private static LocalDate date(String year, String month, String day) {
		return LocalDate.of(Integer.parseInt(year), Integer.parseInt(month), Integer.parseInt(day));
	}

}

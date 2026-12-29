package com.example.inventory.service.excel;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PurchaseDatesTests {

	@ParameterizedTest
	@ValueSource(strings = { "2024-03-05", "2024/3/5", "5 Mar 2024", "05-MAR-2024", "March 5, 2024", "03/05/2024" })
	void readsCommonFormats(String text) {
		assertThat(dates(DateOrder.MONTH_FIRST, text).parse(text)).contains(LocalDate.of(2024, 3, 5));
	}

	@ParameterizedTest
	@ValueSource(strings = { "2024-02-30", "13/13/2024", "31 Feb 2024", "yesterday", "45000" })
	void rejectsWhatIsNotADate(String text) {
		assertThat(dates(DateOrder.MONTH_FIRST, text).parse(text)).isEmpty();
	}

	@Test
	void otherDatesInTheFileSettleTheOrder() {
		PurchaseDates dates = dates(DateOrder.MONTH_FIRST, "03/04/2024", "25/04/2024");

		assertThat(dates.parse("03/04/2024")).contains(LocalDate.of(2024, 4, 3));
		assertThat(dates.notice()).isEmpty();
	}

	@Test
	void usesTheFallbackAndSaysSoWhenNothingSettlesTheOrder() {
		PurchaseDates dates = dates(DateOrder.DAY_FIRST, "03/04/2024");

		assertThat(dates.parse("03/04/2024")).contains(LocalDate.of(2024, 4, 3));
		assertThat(dates.notice()).hasValueSatisfying(notice -> assertThat(notice).contains("day/month/year"));
	}

	private static PurchaseDates dates(DateOrder fallback, String... all) {
		return new PurchaseDates(List.of(all), fallback);
	}

}

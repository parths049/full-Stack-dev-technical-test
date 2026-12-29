package com.example.inventory.service.excel;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import com.example.inventory.WorkbookBuilder;
import com.example.inventory.dto.RowIssue;
import com.example.inventory.exception.InvalidWorkbookException;
import com.example.inventory.model.NewProduct;
import com.example.inventory.model.Product;
import com.example.inventory.service.excel.ParsedWorkbook.ParsedRow;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class WorkbookParserTests {

	private static final String DATE = "2024-03-25";

	private final WorkbookParser parser = new WorkbookParser(
			Clock.fixed(Instant.parse("2025-01-01T12:00:00Z"), ZoneOffset.UTC), DateOrder.MONTH_FIRST);

	@Test
	void readsXlsxAndXls() {
		for (WorkbookBuilder builder : new WorkbookBuilder[] { WorkbookBuilder.xlsx(), WorkbookBuilder.xls() }) {
			ParsedWorkbook result = parse(builder.headers().row("A-1", "Lamp", "Home", DATE, 19.99, 3));

			assertThat(result.issues()).isEmpty();
			assertThat(result.rows()).containsExactly(new ParsedRow(2, new NewProduct("A-1", "Lamp", "Home",
					LocalDate.of(2024, 3, 25), new BigDecimal("19.99"), 3)));
		}
	}

	@Test
	void findsColumnsByNameInAnyOrderAndSkipsBlankRows() {
		ParsedWorkbook result = parse(WorkbookBuilder.xlsx()
			.row()
			.row("quantity", " unit  price ", "Remarks", "Purchase Date", "Category", "Product Name", "PRODUCT SKU")
			.row()
			.row(3, 5, "fragile", DATE, "Home", "Lamp", "A-1")
			.row(null, null, "just a remark"));

		assertThat(result.totalRows()).isEqualTo(1);
		assertThat(result.rows()).singleElement().satisfies(row -> {
			assertThat(row.row()).isEqualTo(4);
			assertThat(row.product().sku()).isEqualTo("A-1");
		});
	}

	@Test
	void evaluatesFormulas() {
		NewProduct product = onlyProduct("=CONCATENATE(\"A\",\"-1\")", "Lamp", "Home",
				"=TEXT(DATE(2024,3,25),\"yyyy-mm-dd\")", "=10/3", "=2+3");

		assertThat(product).isEqualTo(new NewProduct("A-1", "Lamp", "Home", LocalDate.of(2024, 3, 25),
				new BigDecimal("3.33"), 5));
	}

	@Test
	void acceptsRealDateCellsNumericSkusAndCurrencyText() {
		NewProduct product = onlyProduct(5901234123457L, "Lamp", "Home", LocalDate.of(2024, 3, 25), "$1,234.50", "12");

		assertThat(product).isEqualTo(new NewProduct("5901234123457", "Lamp", "Home", LocalDate.of(2024, 3, 25),
				new BigDecimal("1234.50"), 12));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			=1/0            | The formula =1/0 results in #DIV/0!.
			=E2             | The formula =E2 results in a circular reference.
			=NOSUCHFUNC(1)  | The formula =NOSUCHFUNC(1)
			""")
	void reportsFormulasThatFail(String formula, String message) {
		ParsedWorkbook result = parse(WorkbookBuilder.xlsx().headers().row("A-1", "Lamp", "Home", DATE, formula, 1));

		assertThat(result.rows()).isEmpty();
		assertThat(result.issues()).singleElement().satisfies(issue -> {
			assertThat(issue.row()).isEqualTo(2);
			assertThat(issue.column()).isEqualTo("Unit Price");
			assertThat(issue.message()).startsWith(message);
		});
	}

	@Test
	void reportsEveryIssueInARow() {
		ParsedWorkbook result = parse(
				WorkbookBuilder.xlsx().headers().row("A-1", " ", "Home", "2025-01-02", "cheap", 1.5));

		assertThat(result.issues()).extracting(RowIssue::column, RowIssue::message)
			.containsExactly(tuple("Product Name", "The cell is empty."),
					tuple("Purchase Date", "2025-01-02 is in the future."),
					tuple("Unit Price", "\"cheap\" is not a valid number."),
					tuple("Quantity",
							"The quantity must be a whole number up to 2147483647."));
	}

	@Test
	void rejectsNegativeNumbers() {
		ParsedWorkbook result = parse(WorkbookBuilder.xlsx().headers().row("A-1", "Lamp", "Home", DATE, -1, -1));

		assertThat(result.issues()).extracting(RowIssue::column).containsExactly("Unit Price", "Quantity");
	}

	@Test
	void reportsDuplicatesInsideTheFileEvenIfTheDateIsWrittenDifferently() {
		ParsedWorkbook result = parse(WorkbookBuilder.xlsx()
			.headers()
			.row("A-1", "Lamp", "Home", DATE, 1, 1)
			.row("A-1", "Lamp", "Home", "2024-03-26", 1, 1)
			.row("A-1", "Lamp", "Home", "25 Mar 2024", 1, 1));

		assertThat(result.rows()).extracting(ParsedRow::row).containsExactly(2, 3);
		assertThat(result.issues()).singleElement().satisfies(issue -> {
			assertThat(issue.type()).isEqualTo(RowIssue.Type.DUPLICATE);
			assertThat(issue.row()).isEqualTo(4);
			assertThat(issue.message()).contains("row 2");
		});
	}

	@Test
	void rejectsUnusableFiles() {
		assertRejected("not excel".getBytes(), "not a readable Excel workbook");
		assertRejected(WorkbookBuilder.xlsx().build(), "is empty");
		assertRejected(WorkbookBuilder.xlsx().headers().build(), "no data rows");
		assertRejected(WorkbookBuilder.xlsx().row("Product SKU", "Category", "Quantity").row("A", "B", 1).build(),
				"Product Name, Purchase Date, Unit Price");
		assertRejected(WorkbookBuilder.xlsx().row("Quantity", "Quantity").build(), "more than once");
	}

	private void assertRejected(byte[] file, String message) {
		assertThatThrownBy(() -> this.parser.parse(new ByteArrayInputStream(file)))
			.isInstanceOf(InvalidWorkbookException.class)
			.hasMessageContaining(message);
	}

	private NewProduct onlyProduct(Object... values) {
		ParsedWorkbook result = parse(WorkbookBuilder.xlsx().headers().row(values));
		assertThat(result.issues()).isEmpty();
		return result.rows().getFirst().product();
	}

	private ParsedWorkbook parse(WorkbookBuilder builder) {
		return this.parser.parse(new ByteArrayInputStream(builder.build()));
	}

}

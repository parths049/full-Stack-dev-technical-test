package com.example.inventory.service.excel;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.example.inventory.dto.RowIssue;
import com.example.inventory.exception.InvalidWorkbookException;
import com.example.inventory.model.NewProduct;
import com.example.inventory.service.excel.CellReader.CellContent;
import com.example.inventory.service.excel.CellReader.UnreadableCellException;
import com.example.inventory.service.excel.ParsedWorkbook.ParsedRow;

import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Turns the first sheet of an .xlsx or .xls file into validated products and a list of the rows that failed. */
@Component
public class WorkbookParser {

	private static final Pattern NUMBER_TEXT = Pattern
		.compile("(?:[$€£₹]|[A-Z]{3})?\\s*((?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d+)?)");

	private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");

	private final Clock clock;

	private final DateOrder ambiguousDateOrder;

	WorkbookParser(Clock clock, @Value("${app.ambiguous-date-order}") DateOrder ambiguousDateOrder) {
		this.clock = clock;
		this.ambiguousDateOrder = ambiguousDateOrder;
	}

	public ParsedWorkbook parse(InputStream input) {
		try (Workbook workbook = WorkbookFactory.create(input)) {
			return parse(workbook);
		}
		catch (InvalidWorkbookException ex) {
			throw ex;
		}
		catch (EncryptedDocumentException ex) {
			throw new InvalidWorkbookException("The file is password protected. Remove the password and import it again.",
					ex);
		}
		catch (IOException | RuntimeException ex) {
			throw new InvalidWorkbookException(
					"The file is not a readable Excel workbook. Save it as .xlsx or .xls and import it again.", ex);
		}
	}

	private ParsedWorkbook parse(Workbook workbook) {
		if (workbook.getNumberOfSheets() == 0) {
			throw new InvalidWorkbookException("The workbook has no sheets.");
		}
		Sheet sheet = workbook.getSheetAt(0);
		CellReader reader = new CellReader(workbook);
		List<Row> filledRows = new ArrayList<>();
		sheet.forEach(row -> {
			if (hasContent(row, reader)) {
				filledRows.add(row);
			}
		});
		if (filledRows.isEmpty()) {
			throw new InvalidWorkbookException("The first sheet, \"%s\", is empty.".formatted(sheet.getSheetName()));
		}
		Map<Column, Integer> positions = findColumns(filledRows.getFirst(), reader);
		// Text beside the table, such as a remark in column J, does not make a data row.
		List<Row> dataRows = filledRows.stream()
			.skip(1)
			.filter(row -> positions.values().stream().anyMatch(i -> hasContent(row.getCell(i), reader)))
			.toList();
		if (dataRows.isEmpty()) {
			throw new InvalidWorkbookException("The first sheet has the column headers but no data rows.");
		}
		return parseRows(dataRows, positions, reader);
	}

	private Map<Column, Integer> findColumns(Row headerRow, CellReader reader) {
		Map<Column, Integer> positions = new EnumMap<>(Column.class);
		for (Cell cell : headerRow) {
			String header = textOrEmpty(cell, reader).replaceAll("\\s+", " ");
			for (Column column : Column.values()) {
				if (column.header.equalsIgnoreCase(header) && positions.put(column, cell.getColumnIndex()) != null) {
					throw new InvalidWorkbookException(
							"The column \"%s\" appears more than once in the header row.".formatted(column.header));
				}
			}
		}
		String missing = Arrays.stream(Column.values())
			.filter(column -> !positions.containsKey(column))
			.map(column -> column.header)
			.collect(Collectors.joining(", "));
		if (!missing.isEmpty()) {
			throw new InvalidWorkbookException(
					"Columns missing from the header row (row %d of the first sheet): %s.".formatted(
							headerRow.getRowNum() + 1, missing));
		}
		return positions;
	}

	private ParsedWorkbook parseRows(List<Row> dataRows, Map<Column, Integer> positions, CellReader reader) {
		int dateIndex = positions.get(Column.PURCHASE_DATE);
		PurchaseDates dates = new PurchaseDates(
				dataRows.stream().map(row -> textOrEmpty(row.getCell(dateIndex), reader)).toList(),
				this.ambiguousDateOrder);
		LocalDate today = LocalDate.now(this.clock);

		List<ParsedRow> parsed = new ArrayList<>();
		List<RowIssue> issues = new ArrayList<>();
		Map<Key, Integer> firstRowByKey = new HashMap<>();
		for (Row row : dataRows) {
			int rowNumber = row.getRowNum() + 1;
			RowParser rowParser = new RowParser(row, positions, reader, dates, today);
			NewProduct product = rowParser.parse();
			if (product == null) {
				issues.addAll(rowParser.issues);
				continue;
			}
			Integer firstRow = firstRowByKey.putIfAbsent(new Key(product.sku(), product.purchaseDate()), rowNumber);
			if (firstRow != null) {
				issues.add(new RowIssue(rowNumber, null, RowIssue.Type.DUPLICATE,
						"Same Product SKU and Purchase Date as row %d (%s, %s).".formatted(firstRow, product.sku(),
								product.purchaseDate())));
				continue;
			}
			parsed.add(new ParsedRow(rowNumber, product));
		}
		return new ParsedWorkbook(dataRows.size(), parsed, issues, dates.notice().stream().toList());
	}

	private static boolean hasContent(Row row, CellReader reader) {
		for (Cell cell : row) {
			if (hasContent(cell, reader)) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasContent(Cell cell, CellReader reader) {
		try {
			return !reader.read(cell).isEmpty();
		}
		catch (UnreadableCellException ex) {
			return true;
		}
	}

	private static String textOrEmpty(Cell cell, CellReader reader) {
		try {
			return reader.read(cell).text();
		}
		catch (UnreadableCellException ex) {
			return "";
		}
	}

	private record Key(String sku, LocalDate purchaseDate) {
	}

	/** Parses one row and collects every issue in it, so the user can fix them all at once. */
	private static final class RowParser {

		private final Row row;

		private final Map<Column, Integer> positions;

		private final CellReader reader;

		private final PurchaseDates dates;

		private final LocalDate today;

		private final List<RowIssue> issues = new ArrayList<>();

		RowParser(Row row, Map<Column, Integer> positions, CellReader reader, PurchaseDates dates, LocalDate today) {
			this.row = row;
			this.positions = positions;
			this.reader = reader;
			this.dates = dates;
			this.today = today;
		}

		/** Returns null if the row has issues. */
		NewProduct parse() {
			String sku = text(Column.SKU);
			String name = text(Column.NAME);
			String category = text(Column.CATEGORY);
			LocalDate purchaseDate = purchaseDate();
			BigDecimal unitPrice = unitPrice();
			Integer quantity = quantity();
			return this.issues.isEmpty() ? new NewProduct(sku, name, category, purchaseDate, unitPrice, quantity) : null;
		}

		private String text(Column column) {
			CellContent content = required(column);
			if (content == null) {
				return null;
			}
			if (content.text().length() > column.maxLength) {
				return invalid(column, "Longer than %d characters.".formatted(column.maxLength));
			}
			return content.text();
		}

		private LocalDate purchaseDate() {
			CellContent content = required(Column.PURCHASE_DATE);
			if (content == null) {
				return null;
			}
			LocalDate date = content.date() != null ? content.date() : this.dates.parse(content.text()).orElse(null);
			if (date == null) {
				return invalid(Column.PURCHASE_DATE,
						"\"%s\" is not a valid date. %s".formatted(content.text(), PurchaseDates.EXPECTED));
			}
			if (date.isAfter(this.today)) {
				return invalid(Column.PURCHASE_DATE, "%s is in the future.".formatted(date));
			}
			return date;
		}

		private BigDecimal unitPrice() {
			BigDecimal price = number(Column.UNIT_PRICE);
			if (price == null) {
				return null;
			}
			price = price.setScale(2, RoundingMode.HALF_UP);
			if (price.signum() < 0) {
				return invalid(Column.UNIT_PRICE, "The price cannot be negative.");
			}
			if (price.compareTo(MAX_PRICE) > 0) {
				return invalid(Column.UNIT_PRICE, "The price is larger than %s.".formatted(MAX_PRICE));
			}
			return price;
		}

		private Integer quantity() {
			BigDecimal quantity = number(Column.QUANTITY);
			if (quantity == null) {
				return null;
			}
			// Formulas can leave floating-point noise such as 2.9999999999999996.
			quantity = quantity.setScale(9, RoundingMode.HALF_UP);
			if (quantity.signum() < 0) {
				return invalid(Column.QUANTITY, "The quantity cannot be negative.");
			}
			try {
				return quantity.intValueExact();
			}
			catch (ArithmeticException ex) {
				return invalid(Column.QUANTITY, "The quantity must be a whole number up to %d.".formatted(Integer.MAX_VALUE));
			}
		}

		private BigDecimal number(Column column) {
			CellContent content = required(column);
			if (content == null) {
				return null;
			}
			if (content.number() != null && content.date() == null) {
				return BigDecimal.valueOf(content.number());
			}
			Matcher matcher = NUMBER_TEXT.matcher(content.text());
			if (content.date() == null && matcher.matches()) {
				return new BigDecimal(matcher.group(1).replace(",", ""));
			}
			return invalid(column, "\"%s\" is not a valid number.".formatted(content.text()));
		}

		private CellContent required(Column column) {
			try {
				CellContent content = this.reader.read(this.row.getCell(this.positions.get(column)));
				return content.isEmpty() ? invalid(column, "The cell is empty.") : content;
			}
			catch (UnreadableCellException ex) {
				return invalid(column, ex.getMessage());
			}
		}

		private <T> T invalid(Column column, String message) {
			this.issues.add(new RowIssue(this.row.getRowNum() + 1, column.header, RowIssue.Type.INVALID, message));
			return null;
		}

	}

}

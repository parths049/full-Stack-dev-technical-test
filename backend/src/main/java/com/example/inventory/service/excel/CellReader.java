package com.example.inventory.service.excel;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.CellValue;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.Date1904Support;

/** Reads cells of one workbook and evaluates their formulas. */
class CellReader {

	private final FormulaEvaluator evaluator;

	private final DataFormatter formatter = new DataFormatter();

	private final boolean date1904;

	CellReader(Workbook workbook) {
		this.evaluator = workbook.getCreationHelper().createFormulaEvaluator();
		this.date1904 = workbook instanceof Date1904Support support && support.isDate1904();
	}

	/**
	 * @param text the value as text, never null, empty for a blank cell
	 * @param number the value if the cell is numeric, otherwise null
	 * @param date the value if the cell is formatted as a date, otherwise null
	 */
	record CellContent(String text, Double number, LocalDate date) {

		static final CellContent EMPTY = new CellContent("", null, null);

		boolean isEmpty() {
			return this.text.isEmpty();
		}

	}

	static class UnreadableCellException extends Exception {

		UnreadableCellException(String message) {
			super(message);
		}

	}

	CellContent read(Cell cell) throws UnreadableCellException {
		if (cell == null || cell.getCellType() == CellType.BLANK) {
			return CellContent.EMPTY;
		}
		CellValue result = evaluate(cell);
		return switch (result.getCellType()) {
			case STRING -> new CellContent(clean(result.getStringValue()), null, null);
			case NUMERIC -> numeric(cell, result.getNumberValue());
			case BOOLEAN -> new CellContent(result.getBooleanValue() ? "TRUE" : "FALSE", null, null);
			case ERROR -> throw new UnreadableCellException(describeError(cell, result.getErrorValue()));
			default -> CellContent.EMPTY;
		};
	}

	private CellValue evaluate(Cell cell) throws UnreadableCellException {
		try {
			return this.evaluator.evaluate(cell);
		}
		catch (RuntimeException ex) {
			// Unsupported function, link to another workbook, broken syntax. The value cached in the file is not
			// used instead: it can be stale, and some tools write 0 there.
			throw new UnreadableCellException("The formula %s cannot be evaluated. Replace it with its value."
				.formatted(formulaOf(cell)));
		}
	}

	private CellContent numeric(Cell cell, double number) {
		if (DateUtil.isCellDateFormatted(cell)) {
			LocalDate date = DateUtil.getLocalDateTime(number, this.date1904).toLocalDate();
			return new CellContent(date.toString(), number, date);
		}
		// A long barcode in a General cell is displayed as 5.90123E+12, so its digits are taken from the number.
		String text = "General".equals(cell.getCellStyle().getDataFormatString())
				? BigDecimal.valueOf(number).stripTrailingZeros().toPlainString()
				: this.formatter.formatCellValue(cell, this.evaluator);
		return new CellContent(clean(text), number, null);
	}

	private static String describeError(Cell cell, byte code) {
		String error = code == (byte) FormulaError.CIRCULAR_REF.getLongCode() ? "a circular reference"
				: FormulaError.forInt(code).getString();
		return cell.getCellType() == CellType.FORMULA ? "The formula %s results in %s.".formatted(formulaOf(cell), error)
				: "The cell contains the error %s.".formatted(error);
	}

	private static String formulaOf(Cell cell) {
		return "=" + cell.getCellFormula();
	}

	private static String clean(String text) {
		return text.replace('\u00A0', ' ').strip();
	}

}

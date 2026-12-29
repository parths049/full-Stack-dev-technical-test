package com.example.inventory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;

import com.example.inventory.model.Product;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Builds small workbooks for tests. A string that starts with "=" becomes a formula. */
public class WorkbookBuilder {

	private final Workbook workbook;

	private final Sheet sheet;

	private int nextRow;

	private WorkbookBuilder(Workbook workbook) {
		this.workbook = workbook;
		this.sheet = workbook.createSheet("Inventory");
	}

	public static WorkbookBuilder xlsx() {
		return new WorkbookBuilder(new XSSFWorkbook());
	}

	public static WorkbookBuilder xls() {
		return new WorkbookBuilder(new HSSFWorkbook());
	}

	public WorkbookBuilder headers() {
		return row("Product SKU", "Product Name", "Category", "Purchase Date", "Unit Price", "Quantity");
	}

	public WorkbookBuilder row(Object... values) {
		Row row = this.sheet.createRow(this.nextRow++);
		for (int i = 0; i < values.length; i++) {
			if (values[i] != null) {
				set(row.createCell(i), values[i]);
			}
		}
		return this;
	}

	private void set(Cell cell, Object value) {
		switch (value) {
			case String text when text.startsWith("=") -> cell.setCellFormula(text.substring(1));
			case String text -> cell.setCellValue(text);
			case Number number -> cell.setCellValue(number.doubleValue());
			case LocalDate date -> {
				CellStyle style = this.workbook.createCellStyle();
				style.setDataFormat(this.workbook.createDataFormat().getFormat("yyyy-mm-dd"));
				cell.setCellStyle(style);
				cell.setCellValue(date);
			}
			default -> throw new IllegalArgumentException("Unsupported value: " + value);
		}
	}

	public byte[] build() {
		try (this.workbook; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
			this.workbook.write(output);
			return output.toByteArray();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}

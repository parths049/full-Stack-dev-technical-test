package com.example.inventory.service;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.example.inventory.dto.ImportResult;
import com.example.inventory.dto.RowIssue;
import com.example.inventory.exception.InvalidWorkbookException;
import com.example.inventory.model.NewProduct;
import com.example.inventory.repository.ProductRepository;
import com.example.inventory.service.excel.ParsedWorkbook.ParsedRow;
import com.example.inventory.service.excel.ParsedWorkbook;
import com.example.inventory.service.excel.WorkbookParser;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ImportService {

	private static final Comparator<ParsedRow> BY_KEY = Comparator
		.comparing((ParsedRow row) -> row.product().sku())
		.thenComparing(row -> row.product().purchaseDate());

	private final WorkbookParser parser;

	private final ProductRepository products;

	private final TransactionTemplate transaction;

	ImportService(WorkbookParser parser, ProductRepository products, TransactionTemplate transaction) {
		this.parser = parser;
		this.products = products;
		this.transaction = transaction;
	}

	/**
	 * Stores every valid new row and reports the others.
	 * @throws InvalidWorkbookException if the file as a whole cannot be read
	 */
	public ImportResult importWorkbook(InputStream input) {
		ParsedWorkbook workbook = this.parser.parse(input);
		// Always the same order, so that simultaneous imports of the same entries wait for each other and cannot deadlock.
		List<ParsedRow> rows = workbook.rows().stream().sorted(BY_KEY).toList();
		// The transaction starts after the parsing, which can be slow and needs no database connection.
		List<Boolean> inserted = this.transaction
			.execute(status -> rows.stream().map(row -> this.products.insertIfAbsent(row.product()) > 0).toList());

		List<RowIssue> issues = new ArrayList<>(workbook.issues());
		for (int i = 0; i < rows.size(); i++) {
			if (!inserted.get(i)) {
				NewProduct product = rows.get(i).product();
				issues.add(new RowIssue(rows.get(i).row(), null, RowIssue.Type.DUPLICATE,
						"%s with purchase date %s is already in the inventory.".formatted(product.sku(),
								product.purchaseDate())));
			}
		}
		issues.sort(Comparator.comparingInt(RowIssue::row));

		int imported = (int) inserted.stream().filter(Boolean::booleanValue).count();
		int duplicates = (int) issues.stream().filter(issue -> issue.type() == RowIssue.Type.DUPLICATE).count();
		int invalid = workbook.totalRows() - imported - duplicates;
		return new ImportResult(workbook.totalRows(), imported, duplicates, invalid, issues, workbook.notices());
	}

}

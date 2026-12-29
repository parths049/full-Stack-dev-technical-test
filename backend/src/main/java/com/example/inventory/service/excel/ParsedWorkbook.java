package com.example.inventory.service.excel;

import java.util.List;

import com.example.inventory.dto.RowIssue;
import com.example.inventory.model.NewProduct;

public record ParsedWorkbook(int totalRows, List<ParsedRow> rows, List<RowIssue> issues, List<String> notices) {

	public record ParsedRow(int row, NewProduct product) {
	}

}

package com.example.inventory.dto;

import java.util.List;

/**
 * @param totalRows data rows found in the sheet, blank rows excluded
 * @param issues every problem found, ordered by row; an invalid row can have several
 * @param notices remarks about the whole file that did not stop the import
 */
public record ImportResult(int totalRows, int importedRows, int duplicateRows, int invalidRows, List<RowIssue> issues,
		List<String> notices) {
}

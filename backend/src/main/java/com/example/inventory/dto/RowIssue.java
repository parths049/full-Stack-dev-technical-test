package com.example.inventory.dto;

/**
 * Why a row was not imported.
 * @param row the row number as Excel shows it
 * @param column the column header, or null if the issue is about the whole row
 */
public record RowIssue(int row, String column, Type type, String message) {

	public enum Type {

		INVALID, DUPLICATE

	}

}

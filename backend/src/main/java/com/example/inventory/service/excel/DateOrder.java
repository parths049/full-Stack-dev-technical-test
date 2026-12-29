package com.example.inventory.service.excel;

public enum DateOrder {

	MONTH_FIRST("month/day/year"), DAY_FIRST("day/month/year");

	final String label;

	DateOrder(String label) {
		this.label = label;
	}

}

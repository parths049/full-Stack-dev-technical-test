package com.example.inventory.service.excel;

import com.example.inventory.model.Product;

enum Column {

	SKU("Product SKU", 64),
	NAME("Product Name", 255),
	CATEGORY("Category", 255),
	PURCHASE_DATE("Purchase Date", 0),
	UNIT_PRICE("Unit Price", 0),
	QUANTITY("Quantity", 0);

	final String header;

	/** Longest text the database holds; only used for text columns. */
	final int maxLength;

	Column(String header, int maxLength) {
		this.header = header;
		this.maxLength = maxLength;
	}

}

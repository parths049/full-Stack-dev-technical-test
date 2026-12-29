package com.example.inventory.repository;

import java.util.Arrays;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.domain.Sort.Order;

/** The fields the product list can be sorted by. */
public enum ProductSort {

	SKU("sku"),
	NAME("name"),
	CATEGORY("category"),
	PURCHASE_DATE("purchaseDate"),
	UNIT_PRICE("unitPrice"),
	QUANTITY("quantity"),
	STOCK_AGE("stockAgeDays");

	private final String field;

	ProductSort(String field) {
		this.field = field;
	}

	public static Optional<ProductSort> fromField(String field) {
		return Arrays.stream(values()).filter(s -> s.field.equals(field)).findFirst();
	}

	public Sort toSort(Direction direction) {
		Order order = switch (this) {
			case SKU, NAME, CATEGORY -> new Order(direction, this.field).ignoreCase();
			// Stock age is not stored. The oldest stock has the earliest purchase date.
			case STOCK_AGE -> new Order(direction, PURCHASE_DATE.field).reverse();
			default -> new Order(direction, this.field);
		};
		// The id makes the order total, so rows with equal values do not move between pages.
		return Sort.by(order, Order.asc("id"));
	}

}

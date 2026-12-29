package com.example.inventory.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A validated inventory entry that has not been stored yet. */
public record NewProduct(String sku, String name, String category, LocalDate purchaseDate, BigDecimal unitPrice,
		int quantity) {
}

package com.example.inventory.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The validated values of an inventory entry that have not been stored yet. */
public record NewProduct(String sku, String name, String category, LocalDate purchaseDate, BigDecimal unitPrice,
		int quantity) {
}

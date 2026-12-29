package com.example.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import com.example.inventory.model.Product;

public record ProductResponse(Long id, String sku, String name, String category, LocalDate purchaseDate,
		BigDecimal unitPrice, int quantity, long stockAgeDays, long version) {

	public static ProductResponse of(Product product, LocalDate today) {
		return new ProductResponse(product.getId(), product.getSku(), product.getName(), product.getCategory(),
				product.getPurchaseDate(), product.getUnitPrice(), product.getQuantity(),
				ChronoUnit.DAYS.between(product.getPurchaseDate(), today), product.getVersion());
	}

}

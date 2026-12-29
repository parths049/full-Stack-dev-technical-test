package com.example.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;

/**
 * Conditions for the product list. Null means "no condition", and an entry has to meet all the others. Both ends of a
 * range are included.
 * @param search every word has to occur in the SKU, the name or the category
 * @param skuMatch how to compare {@code sku}; contains if null
 * @param nameMatch how to compare {@code name}; contains if null
 * @param category exact categories, of which an entry needs one
 */
public record ProductFilter(@Size(max = 200) String search, @Size(max = 200) String sku, TextMatch skuMatch,
		@Size(max = 200) String name, TextMatch nameMatch, @Size(max = 1000) String[] category,
		@DateTimeFormat(iso = ISO.DATE) LocalDate purchasedFrom, @DateTimeFormat(iso = ISO.DATE) LocalDate purchasedTo,
		BigDecimal minPrice, BigDecimal maxPrice, Integer minQuantity, Integer maxQuantity,
		@Min(0) @Max(MAX_AGE) Integer minAge, @Min(0) @Max(MAX_AGE) Integer maxAge) {

	private static final int MAX_AGE = 1_000_000;

	/** Upper and lower case are the same for all of them. */
	public enum TextMatch {

		CONTAINS, NOT_CONTAINS, EQUALS, STARTS_WITH, ENDS_WITH

	}

}

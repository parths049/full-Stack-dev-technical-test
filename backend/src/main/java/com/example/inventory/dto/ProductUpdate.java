package com.example.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * The new values of an entry. The limits are the same as for an import.
 * @param version the version that was edited, to notice changes made by someone else in the meantime
 */
public record ProductUpdate(@NotBlank @Size(max = 64) String sku, @NotBlank @Size(max = 255) String name,
		@NotBlank @Size(max = 255) String category, @NotNull LocalDate purchaseDate,
		@NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal unitPrice,
		@NotNull @Min(0) Integer quantity, @NotNull Long version) {
}

package com.example.inventory.dto;

import java.math.BigDecimal;

/**
 * @param totalProducts distinct SKUs; one SKU bought on several dates is one product
 * @param totalEntries stored rows (SKU + purchase date)
 */
public record InventorySummary(long totalProducts, long totalEntries, BigDecimal totalValue,
		BigDecimal averageStockAgeDays, long oldestStockAgeDays) {
}

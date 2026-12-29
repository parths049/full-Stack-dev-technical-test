package com.example.inventory.repository;

import java.time.LocalDate;
import java.util.List;

import com.example.inventory.dto.CategoryCount;
import com.example.inventory.dto.InventorySummary;
import com.example.inventory.model.NewProduct;
import com.example.inventory.model.Product;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

	/**
	 * Inserts the product unless its SKU + purchase date is already stored. The database decides, so two imports
	 * running at the same time cannot both store the same entry, and a duplicate does not fail the transaction.
	 * @return 1 if it was inserted, 0 if it already existed
	 */
	@Modifying
	@NativeQuery("""
			INSERT INTO product (sku, name, category, purchase_date, unit_price, quantity)
			VALUES (:#{#product.sku}, :#{#product.name}, :#{#product.category}, :#{#product.purchaseDate},
			        :#{#product.unitPrice}, :#{#product.quantity})
			ON CONFLICT (sku, purchase_date) DO NOTHING
			""")
	int insertIfAbsent(@Param("product") NewProduct product);

	@NativeQuery("""
			SELECT count(DISTINCT sku) AS total_products,
			       count(*) AS total_entries,
			       coalesce(sum(unit_price * quantity), 0) AS total_value,
			       round(coalesce(avg(CAST(:today AS date) - purchase_date), 0), 1) AS average_stock_age_days,
			       coalesce(max(CAST(:today AS date) - purchase_date), 0) AS oldest_stock_age_days
			FROM product
			""")
	InventorySummary summarize(@Param("today") LocalDate today);

	@Query("""
			SELECT new com.example.inventory.dto.CategoryCount(p.category, count(p))
			FROM Product p
			GROUP BY p.category
			ORDER BY lower(p.category), p.category
			""")
	List<CategoryCount> countByCategory();

}

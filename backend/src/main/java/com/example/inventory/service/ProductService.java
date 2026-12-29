package com.example.inventory.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import com.example.inventory.dto.BulkDelete;
import com.example.inventory.dto.CategoryCount;
import com.example.inventory.dto.DeleteResult;
import com.example.inventory.dto.InventorySummary;
import com.example.inventory.dto.ProductFilter;
import com.example.inventory.dto.ProductPage;
import com.example.inventory.dto.ProductResponse;
import com.example.inventory.dto.ProductUpdate;
import com.example.inventory.exception.InvalidProductException;
import com.example.inventory.exception.ProductConflictException;
import com.example.inventory.exception.ProductNotFoundException;
import com.example.inventory.model.NewProduct;
import com.example.inventory.model.Product;
import com.example.inventory.repository.ProductRepository;
import com.example.inventory.repository.ProductSort;
import com.example.inventory.repository.ProductSpecifications;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.jpa.domain.PredicateSpecification;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and changes the inventory. Stock age is always counted up to today, so it is never stored. */
@Service
public class ProductService {

	private final ProductRepository products;

	private final Clock clock;

	ProductService(ProductRepository products, Clock clock) {
		this.products = products;
		this.clock = clock;
	}

	public ProductPage findPage(ProductFilter filter, int page, int size, ProductSort sort, Direction direction) {
		LocalDate today = today();
		Page<Product> found = this.products.findAll(
				Specification.where(ProductSpecifications.matches(filter, today)),
				PageRequest.of(page, size, sort.toSort(direction)));
		return new ProductPage(found.map(product -> ProductResponse.of(product, today)).getContent(), page, size,
				found.getTotalElements());
	}

	public InventorySummary summarize() {
		return this.products.summarize(today());
	}

	public List<CategoryCount> countByCategory() {
		return this.products.countByCategory();
	}

	/**
	 * @throws ProductConflictException if the entry was changed since it was read, or if another entry has the same
	 * SKU and purchase date
	 */
	@Transactional
	public ProductResponse update(long id, ProductUpdate update) {
		LocalDate today = today();
		if (update.purchaseDate().isAfter(today)) {
			throw new InvalidProductException("The purchase date is in the future.");
		}
		Product product = this.products.findById(id).orElseThrow(ProductNotFoundException::new);
		if (product.getVersion() != update.version()) {
			throw changedMeanwhile();
		}
		product.change(new NewProduct(update.sku().strip(), update.name().strip(), update.category().strip(),
				update.purchaseDate(), update.unitPrice(), update.quantity()));
		try {
			return ProductResponse.of(this.products.saveAndFlush(product), today);
		}
		catch (OptimisticLockingFailureException ex) {
			throw changedMeanwhile();
		}
		catch (DataIntegrityViolationException ex) {
			if (!String.valueOf(ex.getMostSpecificCause().getMessage()).contains("uq_product_sku_purchase_date")) {
				throw ex;
			}
			throw new ProductConflictException("Another entry already has SKU %s with purchase date %s."
				.formatted(product.getSku(), product.getPurchaseDate()));
		}
	}

	@Transactional
	public DeleteResult delete(BulkDelete request) {
		PredicateSpecification<Product> chosen = (request.ids() != null) ? ProductSpecifications.hasId(request.ids())
				: ProductSpecifications.matches(request.filter(), today());
		return new DeleteResult(this.products.delete(chosen));
	}

	private LocalDate today() {
		return LocalDate.now(this.clock);
	}

	private static ProductConflictException changedMeanwhile() {
		return new ProductConflictException(
				"Someone else changed this entry while you were editing it. Close this form and edit it again.");
	}

}

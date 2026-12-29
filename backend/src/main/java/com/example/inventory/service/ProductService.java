package com.example.inventory.service;

import java.time.Clock;
import java.time.LocalDate;

import com.example.inventory.dto.InventorySummary;
import com.example.inventory.dto.ProductPage;
import com.example.inventory.dto.ProductResponse;
import com.example.inventory.model.Product;
import com.example.inventory.repository.ProductRepository;
import com.example.inventory.repository.ProductSort;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.stereotype.Service;

/** Reads the inventory. Stock age is always counted up to today, so it is never stored. */
@Service
public class ProductService {

	private final ProductRepository products;

	private final Clock clock;

	ProductService(ProductRepository products, Clock clock) {
		this.products = products;
		this.clock = clock;
	}

	public ProductPage findPage(int page, int size, ProductSort sort, Direction direction) {
		LocalDate today = LocalDate.now(this.clock);
		Page<Product> found = this.products.findAll(PageRequest.of(page, size, sort.toSort(direction)));
		return new ProductPage(found.map(product -> ProductResponse.of(product, today)).getContent(), page, size,
				found.getTotalElements());
	}

	public InventorySummary summarize() {
		return this.products.summarize(LocalDate.now(this.clock));
	}

}

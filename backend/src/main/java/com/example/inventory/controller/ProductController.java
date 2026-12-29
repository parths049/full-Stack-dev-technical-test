package com.example.inventory.controller;

import java.io.IOException;
import java.io.InputStream;

import com.example.inventory.dto.ImportResult;
import com.example.inventory.dto.InventorySummary;
import com.example.inventory.dto.ProductPage;
import com.example.inventory.exception.InvalidWorkbookException;
import com.example.inventory.repository.ProductSort;
import com.example.inventory.service.ImportService;
import com.example.inventory.service.ProductService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

import org.springframework.data.domain.Sort.Direction;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/products")
class ProductController {

	private final ProductService productService;

	private final ImportService importService;

	ProductController(ProductService productService, ImportService importService) {
		this.productService = productService;
		this.importService = importService;
	}

	@GetMapping
	ProductPage list(@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
			@RequestParam(defaultValue = "purchaseDate") String sort,
			@RequestParam(defaultValue = "desc") @Pattern(regexp = "asc|desc") String direction) {
		ProductSort productSort = ProductSort.fromField(sort)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown sort field: " + sort));
		return this.productService.findPage(page, size, productSort, Direction.fromString(direction));
	}

	@GetMapping("/summary")
	InventorySummary summary() {
		return this.productService.summarize();
	}

	@PostMapping("/import")
	ImportResult importWorkbook(@RequestParam("file") MultipartFile file) throws IOException {
		if (file.isEmpty()) {
			throw new InvalidWorkbookException("The file is empty.");
		}
		try (InputStream input = file.getInputStream()) {
			return this.importService.importWorkbook(input);
		}
	}

}

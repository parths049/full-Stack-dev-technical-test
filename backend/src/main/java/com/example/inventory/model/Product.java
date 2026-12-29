package com.example.inventory.model;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

/** A stored inventory entry. Entries are created by the import query of the repository. */
@Entity
public class Product {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String sku;

	private String name;

	private String category;

	private LocalDate purchaseDate;

	private BigDecimal unitPrice;

	private int quantity;

	/** Hibernate increases it with every change and refuses to overwrite a newer one. */
	@Version
	private long version;

	protected Product() {
	}

	public void change(NewProduct values) {
		this.sku = values.sku();
		this.name = values.name();
		this.category = values.category();
		this.purchaseDate = values.purchaseDate();
		this.unitPrice = values.unitPrice();
		this.quantity = values.quantity();
	}

	public Long getId() {
		return this.id;
	}

	public String getSku() {
		return this.sku;
	}

	public String getName() {
		return this.name;
	}

	public String getCategory() {
		return this.category;
	}

	public LocalDate getPurchaseDate() {
		return this.purchaseDate;
	}

	public BigDecimal getUnitPrice() {
		return this.unitPrice;
	}

	public int getQuantity() {
		return this.quantity;
	}

	public long getVersion() {
		return this.version;
	}

}

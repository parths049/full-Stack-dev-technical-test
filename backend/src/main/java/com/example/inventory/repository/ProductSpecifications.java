package com.example.inventory.repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.example.inventory.dto.ProductFilter;
import com.example.inventory.dto.ProductFilter.TextMatch;
import com.example.inventory.model.Product;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Predicate;

import org.springframework.data.jpa.domain.PredicateSpecification;

/** Translates the conditions of the product list to SQL. Values are always sent as parameters. */
public final class ProductSpecifications {

	private static final char ESCAPE = '\\';

	private ProductSpecifications() {
	}

	public static PredicateSpecification<Product> hasId(List<Long> ids) {
		return (product, cb) -> product.get("id").in(ids);
	}

	/** @param today the day up to which stock age is counted */
	public static PredicateSpecification<Product> matches(ProductFilter filter, LocalDate today) {
		return (product, cb) -> {
			List<Predicate> conditions = new ArrayList<>();
			if (filter.search() != null) {
				for (String word : filter.search().strip().split("\\s+")) {
					conditions.add(cb.or(contains(cb, product.get("sku"), word), contains(cb, product.get("name"), word),
							contains(cb, product.get("category"), word)));
				}
			}
			addText(conditions, cb, product.get("sku"), filter.sku(), filter.skuMatch());
			addText(conditions, cb, product.get("name"), filter.name(), filter.nameMatch());
			if (filter.category() != null && filter.category().length > 0) {
				conditions.add(product.get("category").in((Object[]) filter.category()));
			}
			addRange(conditions, cb, product, "purchaseDate", filter.purchasedFrom(), filter.purchasedTo());
			addRange(conditions, cb, product, "unitPrice", filter.minPrice(), filter.maxPrice());
			addRange(conditions, cb, product, "quantity", filter.minQuantity(), filter.maxQuantity());
			// Stock age is not stored. The older the stock, the earlier its purchase date.
			addRange(conditions, cb, product, "purchaseDate",
					filter.maxAge() != null ? today.minusDays(filter.maxAge()) : null,
					filter.minAge() != null ? today.minusDays(filter.minAge()) : null);
			return cb.and(conditions.toArray(Predicate[]::new));
		};
	}

	private static void addText(List<Predicate> conditions, CriteriaBuilder cb, Expression<String> column, String value,
			TextMatch match) {
		if (value == null || value.isBlank()) {
			return;
		}
		String text = value.strip();
		conditions.add(switch (match != null ? match : TextMatch.CONTAINS) {
			case CONTAINS -> contains(cb, column, text);
			case NOT_CONTAINS -> cb.not(contains(cb, column, text));
			case EQUALS -> like(cb, column, escape(text));
			case STARTS_WITH -> like(cb, column, escape(text) + "%");
			case ENDS_WITH -> like(cb, column, "%" + escape(text));
		});
	}

	private static <T extends Comparable<? super T>> void addRange(List<Predicate> conditions, CriteriaBuilder cb,
			From<?, Product> product, String field, T from, T to) {
		if (from != null) {
			conditions.add(cb.greaterThanOrEqualTo(product.<T>get(field), from));
		}
		if (to != null) {
			conditions.add(cb.lessThanOrEqualTo(product.<T>get(field), to));
		}
	}

	private static Predicate contains(CriteriaBuilder cb, Expression<String> column, String text) {
		return like(cb, column, "%" + escape(text) + "%");
	}

	private static Predicate like(CriteriaBuilder cb, Expression<String> column, String pattern) {
		return cb.like(cb.lower(column), pattern.toLowerCase(Locale.ROOT), ESCAPE);
	}

	/** A % or _ that someone types is an ordinary character. */
	private static String escape(String text) {
		return text.replaceAll("[\\\\%_]", "\\\\$0");
	}

}

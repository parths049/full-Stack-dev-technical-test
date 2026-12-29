package com.example.inventory.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * What to delete: either single entries or everything that matches a filter. An empty filter matches the whole
 * inventory.
 */
public record BulkDelete(@Size(min = 1, max = 10_000) List<@NotNull Long> ids, @Valid ProductFilter filter) {

	@AssertTrue(message = "give either ids or a filter")
	boolean isEitherIdsOrFilter() {
		return (this.ids == null) != (this.filter == null);
	}

}

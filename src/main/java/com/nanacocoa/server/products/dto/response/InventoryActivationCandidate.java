package com.nanacocoa.server.products.dto.response;

import com.nanacocoa.server.products.entity.Products;
import java.util.List;

public record InventoryActivationCandidate(String productId, String name, String stockQuantity, String stockVersion) {

	public static InventoryActivationCandidate from(Products product) {
		return new InventoryActivationCandidate(product.getId().toString(), product.getName(),
			Long.toString(product.getStockQuantity()), Long.toString(product.getStockVersion()));
	}

	public record CandidatePage(List<InventoryActivationCandidate> items, int page, int size,
			long totalElements, int totalPages) {}
}

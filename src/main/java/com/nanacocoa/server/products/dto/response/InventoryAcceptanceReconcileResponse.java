package com.nanacocoa.server.products.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record InventoryAcceptanceReconcileResponse(Instant checkedAt, List<Row> rows, Map<Status, Integer> counts) {

	public enum Status {
		MATCHED, STOCK_MISMATCH, AVAILABILITY_MISMATCH, STOCK_AND_AVAILABILITY_MISMATCH,
		PRODUCT_NOT_FOUND, DUPLICATE_PRODUCT, INVALID_FIELDS
	}

	public enum Reason {
		INVALID_PRODUCT_ID, INVALID_STOCK_QUANTITY, INVALID_EXPECTED_AVAILABILITY, INCONSISTENT_EXPECTATION
	}

	public record Row(int rowNumber, String productId,
			@JsonFormat(shape = JsonFormat.Shape.STRING) Long stockQuantity, String expectedAvailability,
			@JsonFormat(shape = JsonFormat.Shape.STRING) Long currentStockQuantity, String currentAvailability,
			Status status, Reason reason) {}
}

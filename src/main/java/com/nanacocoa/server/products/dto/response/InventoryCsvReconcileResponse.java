package com.nanacocoa.server.products.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.nanacocoa.server.products.entity.SaleStatus;

import java.util.List;
import java.util.Map;

public record InventoryCsvReconcileResponse(List<Row> rows, Map<Status, Integer> counts) {

	public enum Status { MATCHED, MISMATCHED, PRODUCT_NOT_FOUND, DUPLICATE_PRODUCT, INVALID_FIELDS }

	public enum Reason { INVALID_PRODUCT_ID, INVALID_STOCK_QUANTITY }

	public record Row(int rowNumber, String productId,
			@JsonFormat(shape = JsonFormat.Shape.STRING) Long stockQuantity,
			@JsonFormat(shape = JsonFormat.Shape.STRING) Long currentStockQuantity,
			@JsonFormat(shape = JsonFormat.Shape.STRING) Long difference, Status status, Reason reason,
			String stockVersion, SaleStatus saleStatus) {}
}

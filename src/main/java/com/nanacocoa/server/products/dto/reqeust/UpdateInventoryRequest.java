package com.nanacocoa.server.products.dto.reqeust;

import com.nanacocoa.server.products.entity.SaleStatus;
import jakarta.validation.constraints.*;

public record UpdateInventoryRequest(
	@NotNull @Min(0) @Max(UpdateInventoryRequest.MAX_STOCK_QUANTITY) Long stockQuantity,
	@NotNull SaleStatus saleStatus,
	@NotNull @Min(0) Long expectedVersion) {

	public static final long MAX_STOCK_QUANTITY = 1_000_000_000L;
}

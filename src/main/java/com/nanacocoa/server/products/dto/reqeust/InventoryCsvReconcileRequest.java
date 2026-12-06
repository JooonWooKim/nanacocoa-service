package com.nanacocoa.server.products.dto.reqeust;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record InventoryCsvReconcileRequest(@NotNull @Size(min = 1, max = 100) List<@NotNull Row> rows) {

	public record Row(JsonNode rowNumber, JsonNode productId, JsonNode stockQuantity, JsonNode expectedAvailability) {}
}

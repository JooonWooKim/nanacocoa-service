package com.nanacocoa.server.products.dto.response;

import com.nanacocoa.server.products.entity.InventoryAdjustment;
import com.nanacocoa.server.products.entity.SaleStatus;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

public record InventoryAdjustmentResponse(Long id, Long operatorId, long previousStockQuantity, long newStockQuantity,
                                          SaleStatus previousSaleStatus, SaleStatus newSaleStatus, Instant adjustedAt) {
    public static InventoryAdjustmentResponse from(InventoryAdjustment adjustment) {
        return new InventoryAdjustmentResponse(adjustment.getId(), adjustment.getOperatorId(),
                adjustment.getPreviousStockQuantity(), adjustment.getNewStockQuantity(),
                adjustment.getPreviousSaleStatus(), adjustment.getNewSaleStatus(),
                adjustment.getAdjustedAt().toInstant(ZoneOffset.UTC));
    }

    public record HistoryPage(List<InventoryAdjustmentResponse> items, int page, int size, long totalElements,
                              int totalPages) {}
}

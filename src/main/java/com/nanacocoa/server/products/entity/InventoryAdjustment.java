package com.nanacocoa.server.products.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "product_inventory_adjustments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InventoryAdjustment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long productId;

    @Column(nullable = false)
    private Long operatorId;

    @Column(nullable = false)
    private long previousStockQuantity;

    @Column(nullable = false)
    private long newStockQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SaleStatus previousSaleStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SaleStatus newSaleStatus;

    @Column(nullable = false)
    private LocalDateTime adjustedAt;

    public InventoryAdjustment(Products product, Long operatorId, long previousStockQuantity,
                               SaleStatus previousSaleStatus, LocalDateTime adjustedAt) {
        this.productId = product.getId();
        this.operatorId = operatorId;
        this.previousStockQuantity = previousStockQuantity;
        this.newStockQuantity = product.getStockQuantity();
        this.previousSaleStatus = previousSaleStatus;
        this.newSaleStatus = product.getSaleStatus();
        this.adjustedAt = adjustedAt;
    }
}

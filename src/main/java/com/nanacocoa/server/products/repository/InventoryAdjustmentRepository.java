package com.nanacocoa.server.products.repository;

import com.nanacocoa.server.products.entity.InventoryAdjustment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryAdjustmentRepository extends JpaRepository<InventoryAdjustment, Long> {
    Page<InventoryAdjustment> findByProductIdOrderByAdjustedAtDescIdDesc(Long productId, Pageable page);
}

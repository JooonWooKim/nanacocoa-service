CREATE TABLE product_inventory_adjustments (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    operator_id BIGINT NOT NULL,
    previous_stock_quantity BIGINT NOT NULL,
    new_stock_quantity BIGINT NOT NULL,
    previous_sale_status VARCHAR(32) NOT NULL,
    new_sale_status VARCHAR(32) NOT NULL,
    adjusted_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_inventory_adjustment_product FOREIGN KEY (product_id) REFERENCES products(id)
);

CREATE INDEX idx_inventory_adjustments_product_time
    ON product_inventory_adjustments (product_id, adjusted_at DESC, id DESC);

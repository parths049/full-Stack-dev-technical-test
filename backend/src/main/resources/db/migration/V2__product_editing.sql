-- Optimistic locking: increases with every edit, so a second person saving an outdated copy is noticed.
ALTER TABLE product ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- The default order of the product list. Date and stock age filters use it too.
CREATE INDEX ix_product_purchase_date ON product (purchase_date DESC, id);

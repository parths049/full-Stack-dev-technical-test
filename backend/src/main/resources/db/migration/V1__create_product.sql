CREATE TABLE product (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sku           VARCHAR(64)    NOT NULL,
    name          VARCHAR(255)   NOT NULL,
    category      VARCHAR(255)   NOT NULL,
    purchase_date DATE           NOT NULL,
    unit_price    NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0),
    quantity      INTEGER        NOT NULL CHECK (quantity >= 0),
    CONSTRAINT uq_product_sku_purchase_date UNIQUE (sku, purchase_date)
);

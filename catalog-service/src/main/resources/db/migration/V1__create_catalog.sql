CREATE TABLE products (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(200) NOT NULL,
    description TEXT,
    category    VARCHAR(50)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE skus (
    id          BIGSERIAL PRIMARY KEY,
    product_id  BIGINT        NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    size        VARCHAR(10)   NOT NULL,
    color       VARCHAR(30)   NOT NULL,
    price       NUMERIC(10,2) NOT NULL CHECK (price > 0),
    CONSTRAINT uq_sku_variant UNIQUE (product_id, size, color)
);

CREATE INDEX idx_skus_product ON skus(product_id);
CREATE INDEX idx_products_category ON products(category);
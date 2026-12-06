CREATE TABLE cart_items (
    id          BIGSERIAL   PRIMARY KEY,
    customer_id UUID        NOT NULL,
    sku_id      BIGINT      NOT NULL,
    quantity    INTEGER     NOT NULL CHECK (quantity BETWEEN 1 AND 10),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_cart_item UNIQUE (customer_id, sku_id)
);
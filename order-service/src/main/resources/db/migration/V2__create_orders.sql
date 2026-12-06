CREATE TABLE orders (
    id            UUID          PRIMARY KEY,
    customer_id   UUID          NOT NULL,
    status        VARCHAR(20)   NOT NULL
                  CHECK (status IN ('PENDING', 'STOCK_RESERVED', 'CONFIRMED', 'CANCELLED')),
    cancel_reason VARCHAR(30)
                  CHECK (cancel_reason IN ('OUT_OF_STOCK', 'PAYMENT_DECLINED')),
    total         NUMERIC(12,2) NOT NULL CHECK (total > 0),
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    -- a cancelled order always says why, and no other order has a reason
    CONSTRAINT chk_cancel_reason CHECK ((status = 'CANCELLED') = (cancel_reason IS NOT NULL))
);

CREATE INDEX idx_orders_customer ON orders (customer_id, created_at DESC);

CREATE TABLE order_items (
    id           BIGSERIAL     PRIMARY KEY,
    order_id     UUID          NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    sku_id       BIGINT        NOT NULL,
    product_id   BIGINT        NOT NULL,
    product_name VARCHAR(200)  NOT NULL,
    size         VARCHAR(10)   NOT NULL,
    color        VARCHAR(30)   NOT NULL,
    unit_price   NUMERIC(10,2) NOT NULL CHECK (unit_price > 0),
    quantity     INTEGER       NOT NULL CHECK (quantity BETWEEN 1 AND 10),
    CONSTRAINT uq_order_item UNIQUE (order_id, sku_id)
);

CREATE TABLE idempotency_keys (
    id              BIGSERIAL    PRIMARY KEY,
    customer_id     UUID         NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL,
    order_id        UUID         NOT NULL REFERENCES orders(id),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_idempotency UNIQUE (customer_id, idempotency_key)
);
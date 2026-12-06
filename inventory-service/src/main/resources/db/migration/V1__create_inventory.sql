CREATE TABLE stock (
    sku_id    BIGINT  PRIMARY KEY,
    available INTEGER NOT NULL CHECK (available >= 0),
    reserved  INTEGER NOT NULL DEFAULT 0 CHECK (reserved >= 0)
);

CREATE TABLE reservations (
    id         BIGSERIAL   PRIMARY KEY,
    order_id   UUID        NOT NULL,
    sku_id     BIGINT      NOT NULL REFERENCES stock(sku_id),
    quantity   INTEGER     NOT NULL CHECK (quantity > 0),
    status     VARCHAR(20) NOT NULL CHECK (status IN ('RESERVED', 'RELEASED', 'COMMITTED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_reservation UNIQUE (order_id, sku_id)
);
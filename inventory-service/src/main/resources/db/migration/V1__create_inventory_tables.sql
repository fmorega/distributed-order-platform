CREATE TABLE inventory_stock (
    sku                VARCHAR(100) PRIMARY KEY,
    available_quantity INTEGER NOT NULL CHECK (available_quantity >= 0),
    reserved_quantity  INTEGER NOT NULL DEFAULT 0 CHECK (reserved_quantity >= 0),
    updated_at         TIMESTAMPTZ NOT NULL
);

CREATE TABLE inventory_reservations (
    id         UUID PRIMARY KEY,
    order_id   UUID NOT NULL,
    sku        VARCHAR(100) NOT NULL REFERENCES inventory_stock(sku),
    quantity   INTEGER NOT NULL CHECK (quantity > 0),
    status     VARCHAR(20) NOT NULL CHECK (status IN ('RESERVED', 'RELEASED')),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT uq_inventory_reservation_order_sku UNIQUE (order_id, sku)
);

CREATE TABLE inbox_messages (
    message_id   UUID PRIMARY KEY,
    message_type VARCHAR(100) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE outbox_messages (
    id             UUID PRIMARY KEY,
    aggregate_id   UUID NOT NULL,
    saga_id        UUID,
    correlation_id UUID NOT NULL,
    causation_id   UUID,
    message_type   VARCHAR(100) NOT NULL,
    destination    VARCHAR(100) NOT NULL,
    message_key    VARCHAR(100) NOT NULL,
    version        INTEGER NOT NULL DEFAULT 1,
    payload        JSONB NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL,
    published_at   TIMESTAMPTZ,
    attempts       INTEGER NOT NULL DEFAULT 0,

    CONSTRAINT chk_outbox_version CHECK (version > 0),
    CONSTRAINT chk_outbox_attempts CHECK (attempts >= 0)
);

CREATE INDEX idx_inventory_outbox_pending
    ON outbox_messages (created_at, id)
    WHERE published_at IS NULL;

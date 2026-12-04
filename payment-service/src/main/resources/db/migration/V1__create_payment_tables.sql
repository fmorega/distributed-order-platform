CREATE TABLE payment_authorizations (
    id                       UUID PRIMARY KEY,
    order_id                 UUID NOT NULL UNIQUE,
    saga_id                  UUID NOT NULL,
    total_amount             NUMERIC(19, 2) NOT NULL CHECK (total_amount > 0),
    currency                 VARCHAR(3) NOT NULL,
    payment_method_reference TEXT NOT NULL,
    status                   VARCHAR(20) NOT NULL,
    failure_reason           TEXT,
    created_at               TIMESTAMPTZ NOT NULL,

    CONSTRAINT chk_payment_status
        CHECK (status IN ('AUTHORIZED', 'REJECTED')),

    CONSTRAINT chk_payment_result
        CHECK (
            (status = 'AUTHORIZED' AND failure_reason IS NULL)
            OR
            (status = 'REJECTED' AND failure_reason IS NOT NULL)
        )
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

CREATE INDEX idx_payment_outbox_pending
    ON outbox_messages (created_at, id)
    WHERE published_at IS NULL;

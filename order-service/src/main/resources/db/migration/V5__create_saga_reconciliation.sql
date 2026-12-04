CREATE TABLE saga_reconciliation (
    id              UUID PRIMARY KEY,
    saga_id         UUID NOT NULL REFERENCES order_sagas(id),
    saga_status     VARCHAR(32) NOT NULL,
    command_id      UUID REFERENCES outbox_messages(id),
    action          VARCHAR(30) NOT NULL,
    reason          TEXT NOT NULL,
    checked_at      TIMESTAMPTZ NOT NULL,

    CONSTRAINT chk_reconciliation_action
        CHECK (action IN ('REQUEUED', 'REVIEW_REQUIRED')),

    CONSTRAINT uq_reconciliation_action
        UNIQUE (saga_id, saga_status, action)
);

CREATE INDEX idx_order_sagas_stale
    ON order_sagas (updated_at, id)
    WHERE status IN ('WAITING_INVENTORY', 'WAITING_PAYMENT', 'COMPENSATING');

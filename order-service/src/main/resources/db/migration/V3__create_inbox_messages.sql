CREATE TABLE inbox_messages (
    message_id   UUID PRIMARY KEY,
    message_type VARCHAR(100) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS simulated_confirmations (
    event_id BIGINT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    recipient_email VARCHAR(255) NOT NULL,
    occurred_at TIMESTAMP(9) WITH TIME ZONE NOT NULL
);

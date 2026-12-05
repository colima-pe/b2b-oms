-- Outbox: events saved with the change that caused them, published later to Kafka
CREATE TABLE outbox_event (
    id           BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id     UUID        NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    order_id     VARCHAR(15) NOT NULL REFERENCES customer_order (order_id),
    type         VARCHAR(20) NOT NULL
        CHECK (type IN ('ORDER_CREATED', 'ORDER_CONFIRMED', 'ORDER_CANCELLED', 'ORDER_REJECTED')),
    reason       VARCHAR(30),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);

CREATE INDEX outbox_event_pending_idx ON outbox_event (id) WHERE published_at IS NULL;

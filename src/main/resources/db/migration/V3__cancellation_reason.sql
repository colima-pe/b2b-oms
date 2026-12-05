-- Tells an order cancelled by the store from one that expired
ALTER TABLE customer_order ADD COLUMN cancellation_reason VARCHAR(10)
    CHECK (cancellation_reason IN ('REQUESTED', 'EXPIRED'));

UPDATE customer_order SET cancellation_reason = 'EXPIRED' WHERE status = 'CANCELLED';

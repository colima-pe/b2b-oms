-- Last failed commit or release, to rotate the retries
ALTER TABLE customer_order ADD COLUMN stock_attempted_at TIMESTAMPTZ;

-- One order per CREATE_ORDER command
CREATE TABLE customer_order (
    order_id            VARCHAR(15)    PRIMARY KEY,
    source_id           UUID           NOT NULL UNIQUE,             -- operation that created it
    store_id            BIGINT         NOT NULL,
    site_id             BIGINT         NOT NULL,
    user_id             BIGINT         NOT NULL,
    country_code        VARCHAR(2)     NOT NULL,
    status              VARCHAR(10)    NOT NULL
        CHECK (status IN ('PENDING', 'CREATED', 'CONFIRMED', 'CANCELLED', 'REJECTED')),
    currency            VARCHAR(3)     NOT NULL,
    total               NUMERIC(12, 2) CHECK (total >= 0),          -- set when stock is reserved
    rejection_reason    VARCHAR(30),
    confirmation_id     VARCHAR(15),                                -- latest CNF received
    confirmation_result VARCHAR(10) CHECK (confirmation_result IN ('ACCEPTED', 'REJECTED')),
    confirmation_reason VARCHAR(30),
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT now(),
    expires_at          TIMESTAMPTZ,
    confirmed_at        TIMESTAMPTZ,
    cancelled_at        TIMESTAMPTZ,
    stock_action        VARCHAR(10) CHECK (stock_action IN ('COMMIT', 'RELEASE'))   -- still owed to pim
);

CREATE INDEX customer_order_store_idx ON customer_order (store_id, created_at DESC);
-- The expiry task only looks at orders waiting for confirmation
CREATE INDEX customer_order_expiry_idx ON customer_order (expires_at) WHERE status = 'CREATED';

CREATE TABLE order_line (
    order_id     VARCHAR(15)    NOT NULL REFERENCES customer_order (order_id),
    product_id   BIGINT         NOT NULL,
    quantity     INTEGER        NOT NULL CHECK (quantity >= 1),
    sku          VARCHAR(30),                                       -- copied from pim
    product_name VARCHAR(150),
    unit_price   NUMERIC(10, 2) CHECK (unit_price >= 0),            -- frozen at reservation
    PRIMARY KEY (order_id, product_id)
);

-- Makes consumers idempotent and replays the original outcome
CREATE TABLE processed_message (
    source_id       UUID        PRIMARY KEY,
    type            VARCHAR(20) NOT NULL,
    store_id        BIGINT      NOT NULL,
    order_id        VARCHAR(15) NOT NULL REFERENCES customer_order (order_id),
    confirmation_id VARCHAR(15),
    result          VARCHAR(10),
    reason          VARCHAR(30),
    processed_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Consecutive numbers of CRT and CNF ids, per country
CREATE TABLE id_sequence (
    prefix       VARCHAR(3) NOT NULL,
    country_code VARCHAR(2) NOT NULL,
    last_value   BIGINT     NOT NULL,
    PRIMARY KEY (prefix, country_code)
);

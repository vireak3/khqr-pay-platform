CREATE TABLE IF NOT EXISTS merchant (
    id                VARCHAR(16) PRIMARY KEY,
    name              VARCHAR(25) NOT NULL,
    bakong_account_id VARCHAR(32) NOT NULL,
    city              VARCHAR(15) NOT NULL
);

CREATE TABLE IF NOT EXISTS payment (
    id              UUID PRIMARY KEY,
    version         BIGINT        NOT NULL,
    merchant_id     VARCHAR(16)   NOT NULL REFERENCES merchant (id),
    md5             VARCHAR(32)   NOT NULL UNIQUE,
    qr_string       TEXT          NOT NULL,
    amount          NUMERIC(18, 2) NOT NULL,
    currency        VARCHAR(3)    NOT NULL,
    bill_number     VARCHAR(25),
    status          VARCHAR(10)   NOT NULL,
    transaction_ref VARCHAR(64) UNIQUE,
    payer_account   VARCHAR(64),
    created_at      TIMESTAMPTZ   NOT NULL,
    expires_at      TIMESTAMPTZ   NOT NULL,
    paid_at         TIMESTAMPTZ,
    event_published BOOLEAN       NOT NULL DEFAULT FALSE
);

CREATE INDEX IF NOT EXISTS idx_payment_status_expires ON payment (status, expires_at);
CREATE INDEX IF NOT EXISTS idx_payment_merchant_created ON payment (merchant_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payment_unpublished ON payment (paid_at) WHERE status = 'PAID' AND event_published = FALSE;

INSERT INTO merchant (id, name, bakong_account_id, city) VALUES
    ('M-1001', 'Sovann Coffee Toul Kork', 'sovann_coffee@aclb', 'Phnom Penh'),
    ('M-1002', 'Angkor Mini Mart', 'angkor_mart@aclb', 'Siem Reap'),
    ('M-1003', 'Mekong Books', 'mekong_books@aclb', 'Kampong Cham'),
    ('M-1004', 'Kampot Pepper Farm', 'kampot_pepper@aclb', 'Kampot')
ON CONFLICT (id) DO NOTHING;

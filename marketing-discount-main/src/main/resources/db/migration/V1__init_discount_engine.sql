CREATE TABLE discount_assets (
    id VARCHAR(36) NOT NULL,
    owner_id VARCHAR(64) NOT NULL,
    type VARCHAR(16) NOT NULL,
    title VARCHAR(128) NOT NULL,
    rule_kind VARCHAR(24) NOT NULL,
    rule_value BIGINT NOT NULL,
    max_discount_cents BIGINT,
    minimum_spend_cents BIGINT NOT NULL,
    product_line VARCHAR(64) NOT NULL,
    valid_from TIMESTAMP(6) NOT NULL,
    valid_until TIMESTAMP(6) NOT NULL,
    status VARCHAR(16) NOT NULL,
    lock_ref VARCHAR(64),
    used_ref VARCHAR(64),
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_discount_assets PRIMARY KEY (id)
);

CREATE INDEX idx_discount_assets_owner ON discount_assets (owner_id, type, status);

CREATE TABLE discount_quotes (
    id VARCHAR(36) NOT NULL,
    owner_id VARCHAR(64) NOT NULL,
    product_line VARCHAR(64) NOT NULL,
    original_amount_cents BIGINT NOT NULL,
    discount_amount_cents BIGINT NOT NULL,
    payable_amount_cents BIGINT NOT NULL,
    calculated_at TIMESTAMP(6) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_discount_quotes PRIMARY KEY (id)
);

CREATE TABLE discount_quote_items (
    quote_id VARCHAR(36) NOT NULL,
    item_order INT NOT NULL,
    asset_id VARCHAR(36) NOT NULL,
    asset_type VARCHAR(16) NOT NULL,
    title VARCHAR(128) NOT NULL,
    rule_kind VARCHAR(24) NOT NULL,
    rule_value BIGINT NOT NULL,
    max_discount_cents BIGINT,
    discount_amount_cents BIGINT NOT NULL,
    CONSTRAINT pk_discount_quote_items PRIMARY KEY (quote_id, item_order),
    CONSTRAINT fk_discount_quote_items_quote
        FOREIGN KEY (quote_id) REFERENCES discount_quotes (id)
);

CREATE TABLE discount_ledgers (
    id VARCHAR(36) NOT NULL,
    order_id VARCHAR(64) NOT NULL,
    quote_id VARCHAR(36) NOT NULL,
    owner_id VARCHAR(64) NOT NULL,
    product_line VARCHAR(64) NOT NULL,
    original_amount_cents BIGINT NOT NULL,
    discount_amount_cents BIGINT NOT NULL,
    payable_amount_cents BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_discount_ledgers PRIMARY KEY (id),
    CONSTRAINT uq_discount_ledgers_order UNIQUE (order_id),
    CONSTRAINT uq_discount_ledgers_quote UNIQUE (quote_id)
);

CREATE TABLE discount_ledger_items (
    ledger_id VARCHAR(36) NOT NULL,
    item_order INT NOT NULL,
    asset_id VARCHAR(36) NOT NULL,
    asset_type VARCHAR(16) NOT NULL,
    title VARCHAR(128) NOT NULL,
    rule_kind VARCHAR(24) NOT NULL,
    rule_value BIGINT NOT NULL,
    max_discount_cents BIGINT,
    discount_amount_cents BIGINT NOT NULL,
    CONSTRAINT pk_discount_ledger_items PRIMARY KEY (ledger_id, item_order),
    CONSTRAINT fk_discount_ledger_items_ledger
        FOREIGN KEY (ledger_id) REFERENCES discount_ledgers (id)
);

CREATE TABLE discount_ledger_entries (
    ledger_id VARCHAR(36) NOT NULL,
    sequence_no INT NOT NULL,
    entry_type VARCHAR(16) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    reason VARCHAR(512),
    occurred_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_discount_ledger_entries PRIMARY KEY (ledger_id, sequence_no),
    CONSTRAINT uq_discount_ledger_entry_key UNIQUE (ledger_id, idempotency_key),
    CONSTRAINT fk_discount_ledger_entries_ledger
        FOREIGN KEY (ledger_id) REFERENCES discount_ledgers (id)
);

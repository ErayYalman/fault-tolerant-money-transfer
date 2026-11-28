CREATE TABLE account_openings (
    id UUID PRIMARY KEY,

    owner_subject VARCHAR(255) NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,

    account_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_account_openings_account
        FOREIGN KEY (account_id)
        REFERENCES accounts(id),

    CONSTRAINT uq_account_openings_owner_idempotency
        UNIQUE (owner_subject, idempotency_key),

    CONSTRAINT uq_account_openings_account_id
        UNIQUE (account_id),

    CONSTRAINT chk_account_openings_fingerprint
        CHECK (request_fingerprint ~ '^[0-9a-f]{64}$')
);

CREATE INDEX idx_account_openings_owner_created
    ON account_openings(owner_subject, created_at DESC);

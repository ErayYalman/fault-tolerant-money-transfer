ALTER TABLE anomaly_scores
    ADD COLUMN source_bank VARCHAR(20),
    ADD COLUMN destination_bank VARCHAR(20),

    ADD COLUMN from_account_id UUID,
    ADD COLUMN to_account_id UUID,

    ADD COLUMN transfer_amount NUMERIC(19, 4),
    ADD COLUMN transfer_currency VARCHAR(3),
    ADD COLUMN transfer_status VARCHAR(30),

    ADD COLUMN transfer_started_at TIMESTAMPTZ,
    ADD COLUMN transfer_debit_requested_at TIMESTAMPTZ,
    ADD COLUMN transfer_debit_completed_at TIMESTAMPTZ,
    ADD COLUMN transfer_credit_requested_at TIMESTAMPTZ,
    ADD COLUMN transfer_credit_completed_at TIMESTAMPTZ,
    ADD COLUMN transfer_completed_at TIMESTAMPTZ,

    ADD COLUMN feature_amount NUMERIC(19, 4),
    ADD COLUMN feature_transaction_duration_ms BIGINT,
    ADD COLUMN feature_debit_processing_time_ms BIGINT,
    ADD COLUMN feature_credit_processing_time_ms BIGINT,
    ADD COLUMN feature_transactions_last_10min INTEGER,
    ADD COLUMN feature_transactions_last_1h INTEGER;

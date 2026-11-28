ALTER TABLE transfers
    ADD COLUMN source_bank VARCHAR(20) NOT NULL DEFAULT 'BANK_A',
    ADD COLUMN destination_bank VARCHAR(20) NOT NULL DEFAULT 'BANK_B';

ALTER TABLE transfers
    ADD CONSTRAINT ck_transfers_source_bank
        CHECK (source_bank IN ('BANK_A', 'BANK_B'));

ALTER TABLE transfers
    ADD CONSTRAINT ck_transfers_destination_bank
        CHECK (destination_bank IN ('BANK_A', 'BANK_B'));

ALTER TABLE transfers
    ADD CONSTRAINT ck_transfers_distinct_banks
        CHECK (source_bank <> destination_bank);

ALTER TABLE accounts
    ADD COLUMN owner_subject VARCHAR(255);

-- Mevcut hesapları rastgele bir Keycloak kullanıcısına atamıyoruz.
UPDATE accounts
SET owner_subject = '__legacy_unowned__'
WHERE owner_subject IS NULL;

ALTER TABLE accounts
    ALTER COLUMN owner_subject SET NOT NULL;

CREATE INDEX idx_accounts_owner_subject
    ON accounts(owner_subject);


-- Bank B ledger artık para çıkışı ve telafi kaydı da tutabilecek.
ALTER TABLE ledger_entries
    DROP CONSTRAINT chk_ledger_entries_entry_type;

ALTER TABLE ledger_entries
    DROP CONSTRAINT chk_ledger_entries_credit_math;

ALTER TABLE ledger_entries
    ADD CONSTRAINT chk_ledger_entries_entry_type
    CHECK (entry_type IN ('DEBIT', 'CREDIT', 'REVERSAL'));

ALTER TABLE ledger_entries
    ADD CONSTRAINT chk_ledger_entries_balance_math
    CHECK (
        (
            entry_type = 'DEBIT'
            AND balance_after = balance_before - amount
        )
        OR
        (
            entry_type IN ('CREDIT', 'REVERSAL')
            AND balance_after = balance_before + amount
        )
    );

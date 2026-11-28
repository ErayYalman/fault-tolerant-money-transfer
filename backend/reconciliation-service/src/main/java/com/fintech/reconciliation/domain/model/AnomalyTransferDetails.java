package com.fintech.reconciliation.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record AnomalyTransferDetails(
        BankCode sourceBank,
        BankCode destinationBank,
        UUID fromAccountId,
        UUID toAccountId,
        BigDecimal amount,
        String currency,
        String transferStatus,
        Instant startedAt,
        Instant debitRequestedAt,
        Instant debitCompletedAt,
        Instant creditRequestedAt,
        Instant creditCompletedAt,
        Instant completedAt) {

    public AnomalyTransferDetails {
        Objects.requireNonNull(sourceBank, "sourceBank must not be null");
        Objects.requireNonNull(destinationBank, "destinationBank must not be null");
        Objects.requireNonNull(fromAccountId, "fromAccountId must not be null");
        Objects.requireNonNull(toAccountId, "toAccountId must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        Objects.requireNonNull(transferStatus, "transferStatus must not be null");
    }
}

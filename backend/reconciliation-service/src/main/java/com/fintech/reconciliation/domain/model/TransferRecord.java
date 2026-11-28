package com.fintech.reconciliation.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record TransferRecord(
        UUID transferId,
        UUID correlationId,
        BigDecimal amount,
        String currency,
        String status,
        Instant startedAt,
        Instant debitRequestedAt,
        Instant debitCompletedAt,
        Instant creditRequestedAt,
        Instant creditCompletedAt,
        Instant completedAt,
        BankCode sourceBank,
        BankCode destinationBank,
        UUID fromAccountId,
        UUID toAccountId) {

    /**
     * Eski test ve çağrı noktalarıyla uyumluluk için
     * kaynak bankası belirtilmeyen kayıtları Bank A, hedef bankasını Bank B kabul eder.
     */
    public TransferRecord(
            UUID transferId,
            UUID correlationId,
            BigDecimal amount,
            String currency,
            String status,
            Instant startedAt,
            Instant debitRequestedAt,
            Instant debitCompletedAt,
            Instant creditRequestedAt,
            Instant creditCompletedAt,
            Instant completedAt) {

        this(
                transferId,
                correlationId,
                amount,
                currency,
                status,
                startedAt,
                debitRequestedAt,
                debitCompletedAt,
                creditRequestedAt,
                creditCompletedAt,
                completedAt,
                BankCode.BANK_A,
                BankCode.BANK_B,
                null,
                null);
    }

    public TransferRecord(
            UUID transferId,
            UUID correlationId,
            BigDecimal amount,
            String currency,
            String status,
            Instant startedAt,
            Instant debitRequestedAt,
            Instant debitCompletedAt,
            Instant creditRequestedAt,
            Instant creditCompletedAt,
            Instant completedAt,
            BankCode sourceBank,
            BankCode destinationBank) {

        this(
                transferId,
                correlationId,
                amount,
                currency,
                status,
                startedAt,
                debitRequestedAt,
                debitCompletedAt,
                creditRequestedAt,
                creditCompletedAt,
                completedAt,
                sourceBank,
                destinationBank,
                null,
                null);
    }

    public TransferRecord {
        Objects.requireNonNull(transferId, "transferId must not be null");
        Objects.requireNonNull(correlationId, "correlationId must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(sourceBank, "sourceBank must not be null");
        Objects.requireNonNull(destinationBank, "destinationBank must not be null");

        if ((fromAccountId == null) != (toAccountId == null)) {
            throw new IllegalArgumentException(
                    "fromAccountId and toAccountId must either both be null or both be present");
        }
    }
}

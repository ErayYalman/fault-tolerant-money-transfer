package com.fintech.reconciliation.infrastructure.client.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.fintech.reconciliation.domain.model.BankCode;

public record TransferSnapshot(
        UUID transferId,
        UUID correlationId,
        BankCode sourceBank,
        BankCode destinationBank,
        UUID fromAccountId,
        UUID toAccountId,
        BigDecimal amount,
        String currency,
        String status,
        Instant startedAt,
        Instant debitRequestedAt,
        Instant debitCompletedAt,
        Instant creditRequestedAt,
        Instant creditCompletedAt,
        Instant completedAt) {
}
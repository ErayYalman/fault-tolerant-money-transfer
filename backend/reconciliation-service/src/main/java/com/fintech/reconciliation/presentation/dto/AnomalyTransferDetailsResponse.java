package com.fintech.reconciliation.presentation.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.fintech.reconciliation.domain.model.AnomalyTransferDetails;
import com.fintech.reconciliation.domain.model.BankCode;

public record AnomalyTransferDetailsResponse(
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

    public static AnomalyTransferDetailsResponse from(
            AnomalyTransferDetails details) {

        if (details == null) {
            return null;
        }

        return new AnomalyTransferDetailsResponse(
                details.sourceBank(),
                details.destinationBank(),
                details.fromAccountId(),
                details.toAccountId(),
                details.amount(),
                details.currency(),
                details.transferStatus(),
                details.startedAt(),
                details.debitRequestedAt(),
                details.debitCompletedAt(),
                details.creditRequestedAt(),
                details.creditCompletedAt(),
                details.completedAt());
    }
}

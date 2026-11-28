package com.fintech.payment.b.application.messaging.command;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

public record DebitRequestedCommand(
        UUID messageId,
        UUID correlationId,
        UUID transferId,
        String ownerSubject,
        String idempotencyKey,
        UUID accountId,
        BigDecimal amount,
        String currency
) {
    public DebitRequestedCommand {
        Objects.requireNonNull(messageId);
        Objects.requireNonNull(correlationId);
        Objects.requireNonNull(transferId);
        Objects.requireNonNull(idempotencyKey);
        Objects.requireNonNull(accountId);
        Objects.requireNonNull(amount);
        Objects.requireNonNull(currency);

        if (idempotencyKey.isBlank()) {
            throw new IllegalArgumentException(
                    "idempotencyKey must not be blank");
        }

        if (amount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "amount must be positive");
        }

        if (currency.isBlank()) {
            throw new IllegalArgumentException(
                    "currency must not be blank");
        }
    }
}

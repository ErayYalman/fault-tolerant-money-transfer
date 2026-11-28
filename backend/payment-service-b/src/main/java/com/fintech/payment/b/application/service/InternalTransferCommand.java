package com.fintech.payment.b.application.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public record InternalTransferCommand(
        BigDecimal amount,
        String currency,
        UUID fromAccountId,
        UUID toAccountId,
        String idempotencyKey
) {
    public InternalTransferCommand {
        Objects.requireNonNull(amount, "amount must not be null");

        if (amount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "amount must be greater than zero");
        }

        try {
            amount = amount.setScale(4, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(
                    "amount must have at most 4 decimal places",
                    exception);
        }

        if (amount.precision() > 19) {
            throw new IllegalArgumentException(
                    "amount exceeds DECIMAL(19,4) precision");
        }

        Objects.requireNonNull(currency, "currency must not be null");
        currency = currency.strip().toUpperCase(Locale.ROOT);

        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "currency must be a valid ISO 4217 currency code",
                    exception);
        }

        Objects.requireNonNull(fromAccountId, "fromAccountId must not be null");
        Objects.requireNonNull(toAccountId, "toAccountId must not be null");

        if (fromAccountId.equals(toAccountId)) {
            throw new IllegalArgumentException(
                    "Source and destination accounts must be different");
        }

        if (idempotencyKey == null
                || idempotencyKey.isBlank()
                || idempotencyKey.length() > 100) {
            throw new IllegalArgumentException(
                    "idempotencyKey must contain between 1 and 100 characters");
        }
    }
}

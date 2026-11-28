package com.fintech.payment.b.application.service;

import java.util.Currency;
import java.util.Locale;

public record OpenAccountCommand(
        String currency,
        String idempotencyKey
) {
    public OpenAccountCommand {
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException(
                    "currency must not be blank");
        }

        currency = currency.strip().toUpperCase(Locale.ROOT);

        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "currency must be a valid ISO 4217 currency code",
                    exception
            );
        }

        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException(
                    "idempotencyKey must not be blank");
        }

        idempotencyKey = idempotencyKey.strip();

        if (idempotencyKey.length() > 100) {
            throw new IllegalArgumentException(
                    "idempotencyKey must not exceed 100 characters");
        }
    }
}

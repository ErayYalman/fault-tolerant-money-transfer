package com.fintech.payment.b.presentation.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.fintech.payment.b.application.service.InternalTransferCommand;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "Request for transferring money between own Bank B accounts")
public record CreateInternalTransferRequest(

        @Schema(description = "Transfer amount", example = "250.00")
        BigDecimal amount,

        @Schema(description = "ISO 4217 currency code", example = "TRY")
        String currency,

        @Schema(description = "Source Bank B account UUID")
        UUID fromAccountId,

        @Schema(description = "Destination Bank B account UUID")
        UUID toAccountId,

        @Schema(description = "Client-generated idempotency key", maxLength = 100)
        String idempotencyKey
) {

    public InternalTransferCommand toCommand() {
        if (amount == null) {
            throw new IllegalArgumentException("amount is required");
        }

        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("currency is required");
        }

        if (fromAccountId == null) {
            throw new IllegalArgumentException("fromAccountId is required");
        }

        if (toAccountId == null) {
            throw new IllegalArgumentException("toAccountId is required");
        }

        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey is required");
        }

        return new InternalTransferCommand(
                amount,
                currency,
                fromAccountId,
                toAccountId,
                idempotencyKey
        );
    }
}

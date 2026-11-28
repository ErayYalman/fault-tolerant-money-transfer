package com.fintech.payment.b.presentation.dto;

import com.fintech.payment.b.application.service.OpenAccountCommand;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

@Schema(description = "Request for opening a new Bank B account")
public record OpenAccountRequest(

        @Schema(
                description = "ISO 4217 currency code",
                example = "TRY",
                required = true)
        String currency,

        @Schema(
                description = "Client-generated idempotency key",
                example = "bank-b-account-opening-001",
                maxLength = 100,
                required = true)
        String idempotencyKey
) {

    public OpenAccountCommand toCommand() {
        return new OpenAccountCommand(currency, idempotencyKey);
    }
}

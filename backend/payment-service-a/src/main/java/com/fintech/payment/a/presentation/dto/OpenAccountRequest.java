package com.fintech.payment.a.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Request for opening a new Bank A account")
public record OpenAccountRequest(

        @Schema(
                description = "ISO 4217 currency code",
                example = "TRY")
        @NotBlank
        @Pattern(regexp = "^[A-Za-z]{3}$")
        String currency,

        @Schema(
                description = "Client-generated idempotency key",
                example = "bank-a-account-opening-001",
                maxLength = 100)
        @NotBlank
        @Size(max = 100)
        String idempotencyKey) {
}

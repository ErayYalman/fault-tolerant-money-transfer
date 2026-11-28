package com.fintech.transfer.presentation.dto.Request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

import com.fintech.transfer.domain.model.BankCode;

@Schema(description = "Request for creating a money transfer")
public record CreateTransferRequest(

                @Schema(description = "Transfer amount", example = "1500.00", minimum = "0.0001") 
                @NotNull @DecimalMin(value = "0.0", inclusive = false) @Digits(integer = 15, fraction = 4) BigDecimal amount,

                @Schema(description = "ISO 4217 currency code. MVP supports TRY.", example = "TRY") 
                @NotBlank @Pattern(regexp = "^[A-Za-z]{3}$") String currency,

                @Schema(description = "Source bank", example = "BANK_A")
                @NotNull
                BankCode sourceBank,

                @Schema(description = "Destination bank", example = "BANK_B")
                @NotNull
                BankCode destinationBank,

                @Schema(
                                description = "Source account UUID belonging to the selected source bank",
                                example = "11111111-1111-1111-1111-111111111111"
                )
                @NotNull UUID fromAccountId,

                @Schema(
                                description = "Recipient account number belonging to the selected destination bank",
                                example = "BANKB-RECIPIENT-001",
                                maxLength = 50
                )
                @NotBlank
                @Size(max = 50)
                String toAccountNumber,

                @Schema(description = "Client-generated idempotency key", example = "swagger-transfer-001", maxLength = 100) 
                @NotBlank @Size(max = 100) String idempotencyKey) {
}
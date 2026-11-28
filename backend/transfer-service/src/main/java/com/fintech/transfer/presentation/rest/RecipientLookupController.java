package com.fintech.transfer.presentation.rest;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fintech.transfer.domain.model.BankCode;
import com.fintech.transfer.domain.port.in.LookupRecipientAccountUseCase;
import com.fintech.transfer.presentation.dto.RecipientLookupResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/recipients")
@Tag(
        name = "Recipients",
        description = "Recipient account verification"
)
public class RecipientLookupController {

    private final LookupRecipientAccountUseCase lookupRecipientAccountUseCase;

    public RecipientLookupController(
            LookupRecipientAccountUseCase lookupRecipientAccountUseCase) {
        this.lookupRecipientAccountUseCase = lookupRecipientAccountUseCase;
    }

    @Operation(
            summary = "Verify recipient account",
            description = """
                    Looks up a recipient account in the selected destination bank.
                    Returns the account number, currency and current account status.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recipient account found"),
            @ApiResponse(responseCode = "400", description = "Invalid bank or account number"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "CUSTOMER role required"),
            @ApiResponse(responseCode = "404", description = "Recipient account not found"),
            @ApiResponse(responseCode = "503", description = "Recipient lookup service unavailable")
    })
    @GetMapping("/{accountNumber}")
    public ResponseEntity<RecipientLookupResponse> findRecipient(
            @Parameter(
                    description = "Recipient account number",
                    required = true
            )
            @PathVariable String accountNumber,

            @RequestParam(
                    name = "bank",
                    defaultValue = "BANK_B"
            )
            BankCode bank) {

        var recipient = lookupRecipientAccountUseCase
                .findByBankAndAccountNumber(bank, accountNumber);

        return ResponseEntity.ok(
                RecipientLookupResponse.from(recipient));
    }
}

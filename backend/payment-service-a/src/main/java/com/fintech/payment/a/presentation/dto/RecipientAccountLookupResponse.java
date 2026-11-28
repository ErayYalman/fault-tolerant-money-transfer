package com.fintech.payment.a.presentation.dto;

import java.util.UUID;

import com.fintech.payment.a.domain.model.Account;

public record RecipientAccountLookupResponse(
        UUID accountId,
        String accountNumber,
        String currency,
        String status
) {

    public static RecipientAccountLookupResponse from(Account account) {
        return new RecipientAccountLookupResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getCurrency(),
                account.getStatus().name()
        );
    }
}

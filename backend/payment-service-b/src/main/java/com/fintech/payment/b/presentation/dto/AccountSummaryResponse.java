package com.fintech.payment.b.presentation.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.fintech.payment.b.domain.model.Account;

public record AccountSummaryResponse(
        UUID accountId,
        String accountNumber,
        BigDecimal balance,
        String currency,
        String status
) {
    public static AccountSummaryResponse from(Account account) {
        return new AccountSummaryResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getBalance(),
                account.getCurrency(),
                account.getStatus().name()
        );
    }
}

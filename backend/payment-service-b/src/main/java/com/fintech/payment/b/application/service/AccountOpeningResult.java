package com.fintech.payment.b.application.service;

import com.fintech.payment.b.domain.model.Account;

public record AccountOpeningResult(
        Account account,
        boolean replayed
) {
}

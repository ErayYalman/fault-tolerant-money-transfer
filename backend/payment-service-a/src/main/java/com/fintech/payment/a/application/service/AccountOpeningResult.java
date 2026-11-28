package com.fintech.payment.a.application.service;

import com.fintech.payment.a.domain.model.Account;

public record AccountOpeningResult(
        Account account,
        boolean replayed) {
}

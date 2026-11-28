package com.fintech.payment.a.application.service;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fintech.payment.a.domain.model.Account;
import com.fintech.payment.a.domain.port.out.AccountRepository;

@Service
public class RecipientAccountQueryService {

    private static final int MAX_ACCOUNT_NUMBER_LENGTH = 50;

    private final AccountRepository accountRepository;

    public RecipientAccountQueryService(
            AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Transactional(readOnly = true)
    public Optional<Account> findByAccountNumber(String accountNumber) {

        if (accountNumber == null || accountNumber.isBlank()) {
            throw new IllegalArgumentException(
                    "accountNumber must not be blank");
        }

        String normalized = accountNumber.strip();

        if (normalized.length() > MAX_ACCOUNT_NUMBER_LENGTH) {
            throw new IllegalArgumentException(
                    "accountNumber must not exceed 50 characters");
        }

        return accountRepository.findByAccountNumber(normalized);
    }
}

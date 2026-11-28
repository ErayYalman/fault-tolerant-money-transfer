package com.fintech.payment.b.application.service;

import com.fintech.payment.b.domain.model.AccountPage;
import com.fintech.payment.b.domain.port.out.AccountRepository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class CustomerAccountQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AccountRepository accountRepository;

    public CustomerAccountQueryService(
            AccountRepository accountRepository
    ) {
        this.accountRepository = accountRepository;
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public AccountPage findOwnedAccounts(
            String ownerSubject,
            int page,
            int size
    ) {
        if (ownerSubject == null || ownerSubject.isBlank()) {
            throw new IllegalArgumentException(
                    "ownerSubject must not be blank");
        }

        if (ownerSubject.length() > 255) {
            throw new IllegalArgumentException(
                    "ownerSubject is too long");
        }

        if (page < 0) {
            throw new IllegalArgumentException(
                    "page must not be negative");
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "size must be between 1 and " + MAX_PAGE_SIZE);
        }

        return accountRepository.findAllByOwnerSubject(
                ownerSubject,
                page,
                size
        );
    }
}

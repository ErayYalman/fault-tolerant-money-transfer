package com.fintech.payment.b.application.service;

import java.util.Optional;
import java.util.UUID;

import com.fintech.payment.b.domain.model.LedgerEntryPage;
import com.fintech.payment.b.domain.port.out.AccountRepository;
import com.fintech.payment.b.domain.port.out.LedgerEntryRepository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class CustomerAccountLedgerQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public CustomerAccountLedgerQueryService(
            AccountRepository accountRepository,
            LedgerEntryRepository ledgerEntryRepository
    ) {
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public Optional<LedgerEntryPage> findOwnedAccountLedger(
            String ownerSubject,
            UUID accountId,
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

        if (accountId == null) {
            throw new IllegalArgumentException(
                    "accountId must not be null");
        }

        if (page < 0) {
            throw new IllegalArgumentException(
                    "page must not be negative");
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "size must be between 1 and " + MAX_PAGE_SIZE);
        }

        boolean ownedByCustomer = accountRepository.findById(accountId)
                .map(account -> account.isOwnedBy(ownerSubject))
                .orElse(false);

        if (!ownedByCustomer) {
            return Optional.empty();
        }

        return Optional.of(
                ledgerEntryRepository.findPageByAccountId(
                        accountId,
                        page,
                        size
                )
        );
    }
}

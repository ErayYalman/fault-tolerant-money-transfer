package com.fintech.payment.b.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import com.fintech.payment.b.domain.model.Account;
import com.fintech.payment.b.domain.model.AccountOpening;
import com.fintech.payment.b.domain.port.out.AccountOpeningRepository;
import com.fintech.payment.b.domain.port.out.AccountRepository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class AccountOpeningTransactionService {

    private final AccountRepository accountRepository;
    private final AccountOpeningRepository accountOpeningRepository;
    private final Clock clock;

    public AccountOpeningTransactionService(
            AccountRepository accountRepository,
            AccountOpeningRepository accountOpeningRepository,
            Clock clock
    ) {
        this.accountRepository = accountRepository;
        this.accountOpeningRepository = accountOpeningRepository;
        this.clock = clock;
    }

    @Transactional
    public AccountOpeningResult open(
            String ownerSubject,
            OpenAccountCommand command,
            String requestFingerprint
    ) {
        Instant now = Instant.now(clock);

        String accountNumber = "BANKB-" +
                UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        .toUpperCase(Locale.ROOT);

        Account account = Account.open(
                UUID.randomUUID(),
                accountNumber,
                ownerSubject,
                command.currency(),
                now
        );

        Account savedAccount = accountRepository.save(account);

        AccountOpening opening = new AccountOpening(
                UUID.randomUUID(),
                ownerSubject,
                command.idempotencyKey(),
                requestFingerprint,
                savedAccount.getId(),
                now
        );

        accountOpeningRepository.save(opening);

        return new AccountOpeningResult(savedAccount, false);
    }
}

package com.fintech.payment.a.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fintech.payment.a.domain.model.Account;
import com.fintech.payment.a.domain.model.AccountOpening;
import com.fintech.payment.a.domain.port.out.AccountOpeningRepository;
import com.fintech.payment.a.domain.port.out.AccountRepository;

@Service
public class AccountOpeningTransactionService {

    private final AccountRepository accountRepository;
    private final AccountOpeningRepository accountOpeningRepository;
    private final Clock clock;

    public AccountOpeningTransactionService(
            AccountRepository accountRepository,
            AccountOpeningRepository accountOpeningRepository,
            Clock clock) {

        this.accountRepository = accountRepository;
        this.accountOpeningRepository = accountOpeningRepository;
        this.clock = clock;
    }

    @Transactional
    public AccountOpeningResult open(
            String ownerSubject,
            OpenAccountCommand command,
            String requestFingerprint) {

        Instant now = Instant.now(clock);

        String accountNumber = "BANKA-" +
                UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        .toUpperCase(Locale.ROOT);

        Account account = Account.open(
                UUID.randomUUID(),
                accountNumber,
                ownerSubject,
                command.currency(),
                now);

        Account savedAccount = accountRepository.save(account);

        AccountOpening opening = new AccountOpening(
                UUID.randomUUID(),
                ownerSubject,
                command.idempotencyKey(),
                requestFingerprint,
                savedAccount.getId(),
                now);

        accountOpeningRepository.save(opening);

        return new AccountOpeningResult(savedAccount, false);
    }
}

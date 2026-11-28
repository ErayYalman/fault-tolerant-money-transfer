package com.fintech.payment.a.application.service;

import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.fintech.payment.a.application.exception.IdempotencyConflictException;
import com.fintech.payment.a.domain.model.Account;
import com.fintech.payment.a.domain.model.AccountOpening;
import com.fintech.payment.a.domain.port.out.AccountOpeningRepository;
import com.fintech.payment.a.domain.port.out.AccountRepository;

@Service
public class AccountOpeningApplicationService {

    private final AccountRepository accountRepository;
    private final AccountOpeningRepository accountOpeningRepository;
    private final AccountOpeningTransactionService transactionService;

    public AccountOpeningApplicationService(
            AccountRepository accountRepository,
            AccountOpeningRepository accountOpeningRepository,
            AccountOpeningTransactionService transactionService) {

        this.accountRepository = accountRepository;
        this.accountOpeningRepository = accountOpeningRepository;
        this.transactionService = transactionService;
    }

    public AccountOpeningResult open(
            String ownerSubject,
            OpenAccountCommand command) {

        if (ownerSubject == null || ownerSubject.isBlank()) {
            throw new IllegalArgumentException(
                    "ownerSubject must not be blank");
        }

        if (command == null) {
            throw new IllegalArgumentException(
                    "command must not be null");
        }

        String fingerprint =
                AccountOpeningRequestFingerprint.from(command);

        Optional<AccountOpening> existing =
                accountOpeningRepository.findByOwnerSubjectAndIdempotencyKey(
                        ownerSubject,
                        command.idempotencyKey());

        if (existing.isPresent()) {
            return toReplayResult(existing.get(), fingerprint);
        }

        try {
            return transactionService.open(
                    ownerSubject,
                    command,
                    fingerprint);

        } catch (DataIntegrityViolationException exception) {

            /*
             * Eşzamanlı iki istek aynı idempotency anahtarıyla gelmiş
             * olabilir. Transaction service'in transaction'ı bu noktaya
             * gelmeden rollback edilmiş durumdadır.
             */
            Optional<AccountOpening> committed =
                    accountOpeningRepository.findByOwnerSubjectAndIdempotencyKey(
                            ownerSubject,
                            command.idempotencyKey());

            if (committed.isEmpty()) {
                throw exception;
            }

            return toReplayResult(committed.get(), fingerprint);
        }
    }

    private AccountOpeningResult toReplayResult(
            AccountOpening existing,
            String requestFingerprint) {

        if (!existing.requestFingerprint().equals(requestFingerprint)) {
            throw new IdempotencyConflictException();
        }

        Account account = accountRepository.findById(existing.accountId())
                .orElseThrow(() -> new IllegalStateException(
                        "Account opening references a missing account"));

        return new AccountOpeningResult(account, true);
    }
}

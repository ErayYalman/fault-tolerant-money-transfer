package com.fintech.payment.b.application.service;

import java.util.Optional;

import org.hibernate.exception.ConstraintViolationException;

import com.fintech.payment.b.application.exception.IdempotencyConflictException;
import com.fintech.payment.b.domain.model.Account;
import com.fintech.payment.b.domain.model.AccountOpening;
import com.fintech.payment.b.domain.port.out.AccountOpeningRepository;
import com.fintech.payment.b.domain.port.out.AccountRepository;

import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class AccountOpeningApplicationService {

    private static final String IDEMPOTENCY_CONSTRAINT =
            "uq_account_openings_owner_idempotency";

    private final AccountRepository accountRepository;
    private final AccountOpeningRepository accountOpeningRepository;
    private final AccountOpeningTransactionService transactionService;

    public AccountOpeningApplicationService(
            AccountRepository accountRepository,
            AccountOpeningRepository accountOpeningRepository,
            AccountOpeningTransactionService transactionService
    ) {
        this.accountRepository = accountRepository;
        this.accountOpeningRepository = accountOpeningRepository;
        this.transactionService = transactionService;
    }

    public AccountOpeningResult open(
            String ownerSubject,
            OpenAccountCommand command
    ) {
        if (ownerSubject == null
                || ownerSubject.isBlank()
                || ownerSubject.length() > 255) {
            throw new IllegalArgumentException(
                    "ownerSubject must contain between 1 and 255 characters");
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
                        command.idempotencyKey()
                );

        if (existing.isPresent()) {
            return toReplayResult(existing.get(), fingerprint);
        }

        try {
            return transactionService.open(
                    ownerSubject,
                    command,
                    fingerprint
            );

        } catch (RuntimeException exception) {

            if (!isOwnerIdempotencyViolation(exception)) {
                throw exception;
            }

            Optional<AccountOpening> committed =
                    accountOpeningRepository.findByOwnerSubjectAndIdempotencyKey(
                            ownerSubject,
                            command.idempotencyKey()
                    );

            if (committed.isEmpty()) {
                throw exception;
            }

            return toReplayResult(
                    committed.get(),
                    fingerprint
            );
        }
    }

    private AccountOpeningResult toReplayResult(
            AccountOpening existing,
            String requestFingerprint
    ) {
        if (!existing.requestFingerprint().equals(requestFingerprint)) {
            throw new IdempotencyConflictException(
                    "Idempotency key was reused with different request content");
        }

        Account account = accountRepository.findById(existing.accountId())
                .orElseThrow(() -> new IllegalStateException(
                        "Account opening references a missing account"));

        return new AccountOpeningResult(account, true);
    }

    private boolean isOwnerIdempotencyViolation(Throwable exception) {
        Throwable current = exception;

        while (current != null) {
            if (current instanceof ConstraintViolationException violation) {
                return "23505".equals(violation.getSQLState())
                        && IDEMPOTENCY_CONSTRAINT.equals(
                                violation.getConstraintName());
            }

            current = current.getCause();
        }

        return false;
    }
}

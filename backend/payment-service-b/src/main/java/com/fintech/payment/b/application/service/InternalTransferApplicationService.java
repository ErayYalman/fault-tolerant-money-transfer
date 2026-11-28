package com.fintech.payment.b.application.service;

import java.util.Optional;

import org.hibernate.exception.ConstraintViolationException;

import com.fintech.payment.b.application.exception.IdempotencyConflictException;
import com.fintech.payment.b.domain.model.InternalTransfer;
import com.fintech.payment.b.domain.port.out.InternalTransferRepository;

import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class InternalTransferApplicationService {

    private static final String IDEMPOTENCY_CONSTRAINT =
            "uq_internal_transfers_owner_idempotency";

    private final InternalTransferRepository internalTransferRepository;
    private final InternalTransferTransactionService transactionService;

    public InternalTransferApplicationService(
            InternalTransferRepository internalTransferRepository,
            InternalTransferTransactionService transactionService
    ) {
        this.internalTransferRepository = internalTransferRepository;
        this.transactionService = transactionService;
    }

    public InternalTransferResult execute(
            String ownerSubject,
            InternalTransferCommand command
    ) {
        if (ownerSubject == null || ownerSubject.isBlank()
                || ownerSubject.length() > 255) {
            throw new IllegalArgumentException(
                    "ownerSubject must contain between 1 and 255 characters");
        }

        if (command == null) {
            throw new IllegalArgumentException("command must not be null");
        }

        String requestFingerprint =
                InternalTransferRequestFingerprint.from(command);

        Optional<InternalTransfer> existing =
                internalTransferRepository.findByOwnerSubjectAndIdempotencyKey(
                        ownerSubject,
                        command.idempotencyKey());

        if (existing.isPresent()) {
            return toReplayResult(existing.get(), requestFingerprint);
        }

        try {
            return transactionService.execute(
                    ownerSubject,
                    command,
                    requestFingerprint);

        } catch (RuntimeException exception) {

            if (!isOwnerIdempotencyViolation(exception)) {
                throw exception;
            }

            Optional<InternalTransfer> committed =
                    internalTransferRepository.findByOwnerSubjectAndIdempotencyKey(
                            ownerSubject,
                            command.idempotencyKey());

            if (committed.isEmpty()) {
                throw exception;
            }

            return toReplayResult(
                    committed.get(),
                    requestFingerprint);
        }
    }

    private InternalTransferResult toReplayResult(
            InternalTransfer existing,
            String requestFingerprint
    ) {
        if (!existing.requestFingerprint().equals(requestFingerprint)) {
            throw new IdempotencyConflictException(
                    "Idempotency key was reused with different request content");
        }

        return new InternalTransferResult(existing, true);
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

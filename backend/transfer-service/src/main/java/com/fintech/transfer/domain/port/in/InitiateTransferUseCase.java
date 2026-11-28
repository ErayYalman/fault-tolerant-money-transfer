package com.fintech.transfer.domain.port.in;

import java.math.BigDecimal;
import java.util.UUID;

import com.fintech.transfer.domain.model.BankCode;
import com.fintech.transfer.domain.model.Transfer;

public interface InitiateTransferUseCase {

    CreateTransferResult execute(InitiateTransferCommand command);

    record InitiateTransferCommand(
            BigDecimal amount,
            String currency,
            UUID fromAccountId,
            String toAccountNumber,
            String idempotencyKey,
            String ownerSubject,
            BankCode sourceBank,
            BankCode destinationBank) {

        public InitiateTransferCommand {
            java.util.Objects.requireNonNull(sourceBank);
            java.util.Objects.requireNonNull(destinationBank);

            if (sourceBank == destinationBank) {
                throw new IllegalArgumentException(
                        "Source and destination banks must be different");
            }
        }

        // Mevcut testleri ve eski kullanımları korumak için.
        public InitiateTransferCommand(
                BigDecimal amount,
                String currency,
                UUID fromAccountId,
                String toAccountNumber,
                String idempotencyKey,
                String ownerSubject) {
            this(
                    amount,
                    currency,
                    fromAccountId,
                    toAccountNumber,
                    idempotencyKey,
                    ownerSubject,
                    BankCode.BANK_A,
                    BankCode.BANK_B);
        }
    }

    record CreateTransferResult(
            Transfer transfer,
            boolean created) {
    }
}

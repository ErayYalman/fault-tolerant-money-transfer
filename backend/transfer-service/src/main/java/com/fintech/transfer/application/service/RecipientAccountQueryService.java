package com.fintech.transfer.application.service;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.fintech.transfer.domain.exception.RecipientAccountNotFoundException;
import com.fintech.transfer.domain.model.BankCode;
import com.fintech.transfer.domain.model.RecipientAccount;
import com.fintech.transfer.domain.port.in.LookupRecipientAccountUseCase;
import com.fintech.transfer.domain.port.out.BankARecipientAccountLookupPort;
import com.fintech.transfer.domain.port.out.RecipientAccountLookupPort;

@Service
public class RecipientAccountQueryService
        implements LookupRecipientAccountUseCase {

    private static final int MAX_ACCOUNT_NUMBER_LENGTH = 50;

    private final BankARecipientAccountLookupPort bankARecipientAccountLookupPort;
    private final RecipientAccountLookupPort bankBRecipientAccountLookupPort;

    public RecipientAccountQueryService(
            BankARecipientAccountLookupPort bankARecipientAccountLookupPort,
            RecipientAccountLookupPort bankBRecipientAccountLookupPort) {
        this.bankARecipientAccountLookupPort = bankARecipientAccountLookupPort;
        this.bankBRecipientAccountLookupPort = bankBRecipientAccountLookupPort;
    }

    @Override
    public RecipientAccount findByBankAndAccountNumber(
            BankCode bankCode,
            String accountNumber) {

        if (bankCode == null) {
            throw new IllegalArgumentException(
                    "bankCode must not be null");
        }

        if (accountNumber == null || accountNumber.isBlank()) {
            throw new IllegalArgumentException(
                    "accountNumber must not be blank");
        }

        String normalized = accountNumber.strip();

        if (normalized.length() > MAX_ACCOUNT_NUMBER_LENGTH) {
            throw new IllegalArgumentException(
                    "accountNumber must not exceed 50 characters");
        }

        Optional<RecipientAccount> recipient = switch (bankCode) {
            case BANK_A ->
                    bankARecipientAccountLookupPort.findByAccountNumber(normalized);

            case BANK_B ->
                    bankBRecipientAccountLookupPort.findByAccountNumber(normalized);
        };

        return recipient.orElseThrow(
                () -> new RecipientAccountNotFoundException(normalized));
    }
}

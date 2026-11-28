package com.fintech.transfer.domain.port.in;

import com.fintech.transfer.domain.model.BankCode;
import com.fintech.transfer.domain.model.RecipientAccount;

public interface LookupRecipientAccountUseCase {

    RecipientAccount findByBankAndAccountNumber(
            BankCode bankCode,
            String accountNumber);

    /**
     * Existing API compatibility.
     * The current public recipient lookup endpoint targets Bank B.
     */
    default RecipientAccount findByAccountNumber(String accountNumber) {
        return findByBankAndAccountNumber(
                BankCode.BANK_B,
                accountNumber);
    }
}

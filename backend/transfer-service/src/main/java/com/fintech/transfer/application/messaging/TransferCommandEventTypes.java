package com.fintech.transfer.application.messaging;

import com.fintech.transfer.domain.model.BankCode;

public final class TransferCommandEventTypes {

    private TransferCommandEventTypes() {
    }

    public static final String DEBIT_REQUESTED_BANK_A =
            "debit-requested-bank-a";

    public static final String DEBIT_REQUESTED_BANK_B =
            "debit-requested-bank-b";

    public static final String CREDIT_REQUESTED_BANK_A =
            "credit-requested-bank-a";

    public static final String CREDIT_REQUESTED_BANK_B =
            "credit-requested-bank-b";

    public static final String DEBIT_COMPENSATE_BANK_A =
            "debit-compensate-bank-a";

    public static final String DEBIT_COMPENSATE_BANK_B =
            "debit-compensate-bank-b";

    public static String debitRequested(BankCode bankCode) {
        return switch (bankCode) {
            case BANK_A -> DEBIT_REQUESTED_BANK_A;
            case BANK_B -> DEBIT_REQUESTED_BANK_B;
        };
    }

    public static String creditRequested(BankCode bankCode) {
        return switch (bankCode) {
            case BANK_A -> CREDIT_REQUESTED_BANK_A;
            case BANK_B -> CREDIT_REQUESTED_BANK_B;
        };
    }

    public static String debitCompensate(BankCode bankCode) {
        return switch (bankCode) {
            case BANK_A -> DEBIT_COMPENSATE_BANK_A;
            case BANK_B -> DEBIT_COMPENSATE_BANK_B;
        };
    }
}

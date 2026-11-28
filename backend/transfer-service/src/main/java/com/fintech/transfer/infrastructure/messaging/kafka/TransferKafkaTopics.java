package com.fintech.transfer.infrastructure.messaging.kafka;

public final class TransferKafkaTopics {

    private TransferKafkaTopics() {
    }

    // Bank A commands
    public static final String BANK_A_DEBIT_REQUESTED =
            "transfer.commands.bank-a.debit-requested";

    public static final String BANK_A_CREDIT_REQUESTED =
            "transfer.commands.bank-a.credit-requested";

    public static final String BANK_A_DEBIT_COMPENSATE =
            "transfer.commands.bank-a.debit-compensate";

    // Bank B commands
    public static final String BANK_B_DEBIT_REQUESTED =
            "transfer.commands.bank-b.debit-requested";

    public static final String BANK_B_CREDIT_REQUESTED =
            "transfer.commands.bank-b.credit-requested";

    public static final String BANK_B_DEBIT_COMPENSATE =
            "transfer.commands.bank-b.debit-compensate";

    // Legacy command topics: drain messages published before topic migration.
    public static final String LEGACY_DEBIT_REQUESTED =
            "transfer.commands.debit-requested";

    public static final String LEGACY_CREDIT_REQUESTED =
            "transfer.commands.credit-requested";

    public static final String LEGACY_DEBIT_COMPENSATE =
            "transfer.commands.debit-compensate";

    // Backward-compatible aliases for existing tests and references.
    public static final String DEBIT_REQUESTED =
            BANK_A_DEBIT_REQUESTED;

    public static final String CREDIT_REQUESTED =
            BANK_B_CREDIT_REQUESTED;

    public static final String DEBIT_COMPENSATE =
            BANK_A_DEBIT_COMPENSATE;

    // Events: payment services -> transfer-service
    public static final String DEBIT_COMPLETED =
            "transfer.events.debit-completed";

    public static final String DEBIT_FAILED =
            "transfer.events.debit-failed";

    public static final String CREDIT_COMPLETED =
            "transfer.events.credit-completed";

    public static final String CREDIT_FAILED =
            "transfer.events.credit-failed";

    public static final String DEBIT_COMPENSATED =
            "transfer.events.debit-compensated";
}

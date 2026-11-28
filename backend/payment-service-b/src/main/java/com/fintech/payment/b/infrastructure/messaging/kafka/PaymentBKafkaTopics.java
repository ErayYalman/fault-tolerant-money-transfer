package com.fintech.payment.b.infrastructure.messaging.kafka;

public final class PaymentBKafkaTopics {

    private PaymentBKafkaTopics() {
    }

    public static final String BANK_B_CREDIT_REQUESTED =
            "transfer.commands.bank-b.credit-requested";

    public static final String LEGACY_CREDIT_REQUESTED =
            "transfer.commands.credit-requested";

    public static final String CREDIT_REQUESTED =
            BANK_B_CREDIT_REQUESTED;

    public static final String CREDIT_COMPLETED = "transfer.events.credit-completed";

    public static final String CREDIT_FAILED = "transfer.events.credit-failed";

    public static final String BANK_B_DEBIT_REQUESTED =
            "transfer.commands.bank-b.debit-requested";

    public static final String DEBIT_COMPLETED =
            "transfer.events.debit-completed";

    public static final String DEBIT_FAILED =
            "transfer.events.debit-failed";

    public static final String DEBIT_COMPENSATED =
            "transfer.events.debit-compensated";

    public static final String BANK_B_DEBIT_COMPENSATE =
            "transfer.commands.bank-b.debit-compensate";
}

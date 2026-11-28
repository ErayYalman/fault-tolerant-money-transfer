package com.fintech.payment.a.infrastructure.messaging.kafka;

public final class PaymentKafkaTopics {

        private PaymentKafkaTopics() {
        }

        public static final String BANK_A_DEBIT_REQUESTED =
                "transfer.commands.bank-a.debit-requested";

        public static final String BANK_A_DEBIT_COMPENSATE =
                "transfer.commands.bank-a.debit-compensate";

        public static final String BANK_A_CREDIT_REQUESTED =
                "transfer.commands.bank-a.credit-requested";

        public static final String LEGACY_DEBIT_REQUESTED =
                "transfer.commands.debit-requested";

        public static final String LEGACY_DEBIT_COMPENSATE =
                "transfer.commands.debit-compensate";

        // Existing references remain compatible.
        public static final String DEBIT_REQUESTED =
                BANK_A_DEBIT_REQUESTED;

        public static final String DEBIT_COMPENSATE =
                BANK_A_DEBIT_COMPENSATE;

        public static final String CREDIT_REQUESTED =
                BANK_A_CREDIT_REQUESTED;

        public static final String DEBIT_COMPLETED = "transfer.events.debit-completed";

        public static final String DEBIT_FAILED = "transfer.events.debit-failed";

        public static final String DEBIT_COMPENSATED = "transfer.events.debit-compensated";

        public static final String CREDIT_COMPLETED =
                "transfer.events.credit-completed";

        public static final String CREDIT_FAILED =
                "transfer.events.credit-failed";
}
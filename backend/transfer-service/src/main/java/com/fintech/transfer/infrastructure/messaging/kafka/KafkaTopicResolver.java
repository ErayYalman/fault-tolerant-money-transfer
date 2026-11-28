package com.fintech.transfer.infrastructure.messaging.kafka;

import org.springframework.stereotype.Component;

import com.fintech.transfer.application.messaging.TransferCommandEventTypes;

@Component
public class KafkaTopicResolver {

    public String resolve(String eventType) {
        return switch (eventType) {

            // Bank A commands
            case TransferCommandEventTypes.DEBIT_REQUESTED_BANK_A ->
                    TransferKafkaTopics.BANK_A_DEBIT_REQUESTED;

            case TransferCommandEventTypes.CREDIT_REQUESTED_BANK_A ->
                    TransferKafkaTopics.BANK_A_CREDIT_REQUESTED;

            case TransferCommandEventTypes.DEBIT_COMPENSATE_BANK_A ->
                    TransferKafkaTopics.BANK_A_DEBIT_COMPENSATE;

            // Bank B commands
            case TransferCommandEventTypes.DEBIT_REQUESTED_BANK_B ->
                    TransferKafkaTopics.BANK_B_DEBIT_REQUESTED;

            case TransferCommandEventTypes.CREDIT_REQUESTED_BANK_B ->
                    TransferKafkaTopics.BANK_B_CREDIT_REQUESTED;

            case TransferCommandEventTypes.DEBIT_COMPENSATE_BANK_B ->
                    TransferKafkaTopics.BANK_B_DEBIT_COMPENSATE;

            // Legacy outbox event types
            case "debit-requested" ->
                    TransferKafkaTopics.BANK_A_DEBIT_REQUESTED;

            case "credit-requested" ->
                    TransferKafkaTopics.BANK_B_CREDIT_REQUESTED;

            case "debit-compensate" ->
                    TransferKafkaTopics.BANK_A_DEBIT_COMPENSATE;

            // Payment events
            case "debit-completed" ->
                    TransferKafkaTopics.DEBIT_COMPLETED;

            case "debit-failed" ->
                    TransferKafkaTopics.DEBIT_FAILED;

            case "credit-completed" ->
                    TransferKafkaTopics.CREDIT_COMPLETED;

            case "credit-failed" ->
                    TransferKafkaTopics.CREDIT_FAILED;

            case "debit-compensated" ->
                    TransferKafkaTopics.DEBIT_COMPENSATED;

            default -> throw new IllegalArgumentException(
                    "Unsupported outbox message type: " + eventType
            );
        };
    }
}

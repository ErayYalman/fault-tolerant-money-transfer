package com.fintech.payment.b.infrastructure.messaging.kafka;

import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class PaymentBKafkaTopicResolver {

    public String resolve(String eventType) {
        return switch (eventType) {
            case "credit-completed" ->
                PaymentBKafkaTopics.CREDIT_COMPLETED;

            case "credit-failed" ->
                PaymentBKafkaTopics.CREDIT_FAILED;

            case "debit-completed" ->
                PaymentBKafkaTopics.DEBIT_COMPLETED;

            case "debit-failed" ->
                PaymentBKafkaTopics.DEBIT_FAILED;

            case "debit-compensated" ->
                PaymentBKafkaTopics.DEBIT_COMPENSATED;

            default -> throw new IllegalArgumentException(
                    "Unsupported payment outbox event type: " + eventType);
        };
    }
}
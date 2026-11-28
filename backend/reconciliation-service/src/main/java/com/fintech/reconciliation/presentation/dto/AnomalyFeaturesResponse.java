package com.fintech.reconciliation.presentation.dto;

import java.math.BigDecimal;

import com.fintech.reconciliation.domain.model.AnomalyFeatures;

public record AnomalyFeaturesResponse(
        BigDecimal amount,
        long transactionDurationMs,
        long debitProcessingTimeMs,
        long creditProcessingTimeMs,
        int transactionsLast10min,
        int transactionsLast1h) {

    public static AnomalyFeaturesResponse from(AnomalyFeatures features) {
        if (features == null) {
            return null;
        }

        return new AnomalyFeaturesResponse(
                features.amount(),
                features.transactionDurationMs(),
                features.debitProcessingTime(),
                features.creditProcessingTime(),
                features.transactionsLast10min(),
                features.transactionsLast1h());
    }
}

package com.fintech.reconciliation.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record AnomalyScoreRecord(
        UUID transferId,
        UUID correlationId,
        double anomalyScore,
        String modelVersion,
        boolean isAnomaly,
        Instant scoredAt,
        AnomalyTransferDetails transferDetails,
        AnomalyFeatures features,
        Double anomalyScoreThreshold) {

    public AnomalyScoreRecord(
            UUID transferId,
            UUID correlationId,
            double anomalyScore,
            String modelVersion,
            boolean isAnomaly,
            Instant scoredAt) {

        this(
                transferId,
                correlationId,
                anomalyScore,
                modelVersion,
                isAnomaly,
                scoredAt,
                null,
                null,
                null);
    }

    public AnomalyScoreRecord(
            UUID transferId,
            UUID correlationId,
            double anomalyScore,
            String modelVersion,
            boolean isAnomaly,
            Instant scoredAt,
            AnomalyTransferDetails transferDetails,
            AnomalyFeatures features) {

        this(
                transferId,
                correlationId,
                anomalyScore,
                modelVersion,
                isAnomaly,
                scoredAt,
                transferDetails,
                features,
                null);
    }

    public AnomalyScoreRecord {
        Objects.requireNonNull(transferId, "transferId must not be null");
        Objects.requireNonNull(correlationId, "correlationId must not be null");
        Objects.requireNonNull(modelVersion, "modelVersion must not be null");
        Objects.requireNonNull(scoredAt, "scoredAt must not be null");

        if (!Double.isFinite(anomalyScore)
                || anomalyScore < 0
                || anomalyScore > 1) {
            throw new IllegalArgumentException(
                    "anomalyScore must be between 0 and 1");
        }

        if (anomalyScoreThreshold != null) {
            if (!Double.isFinite(anomalyScoreThreshold)
                    || anomalyScoreThreshold < 0
                    || anomalyScoreThreshold > 1) {
                throw new IllegalArgumentException(
                        "anomalyScoreThreshold must be between 0 and 1");
            }

            if (isAnomaly != (anomalyScore >= anomalyScoreThreshold)) {
                throw new IllegalArgumentException(
                        "isAnomaly must match anomalyScore and anomalyScoreThreshold");
            }
        }
    }
}

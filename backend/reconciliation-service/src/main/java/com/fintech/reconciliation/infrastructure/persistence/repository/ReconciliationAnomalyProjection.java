package com.fintech.reconciliation.infrastructure.persistence.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public interface ReconciliationAnomalyProjection {

    UUID getRunId();

    LocalDate getBusinessDate();

    UUID getTransferId();

    UUID getCorrelationId();

    double getAnomalyScore();

    String getModelVersion();

    boolean getAnomaly();

    Instant getScoredAt();

    String getSourceBank();

    String getDestinationBank();

    UUID getFromAccountId();

    UUID getToAccountId();

    BigDecimal getTransferAmount();

    String getTransferCurrency();

    String getTransferStatus();

    Instant getTransferStartedAt();

    Instant getTransferDebitRequestedAt();

    Instant getTransferDebitCompletedAt();

    Instant getTransferCreditRequestedAt();

    Instant getTransferCreditCompletedAt();

    Instant getTransferCompletedAt();

    BigDecimal getFeatureAmount();

    Long getFeatureTransactionDurationMs();

    Long getFeatureDebitProcessingTimeMs();

    Long getFeatureCreditProcessingTimeMs();

    Integer getFeatureTransactionsLast10min();

    Integer getFeatureTransactionsLast1h();

    Double getAnomalyScoreThreshold();
}

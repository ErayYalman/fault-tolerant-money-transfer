package com.fintech.reconciliation.infrastructure.persistence.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.fintech.reconciliation.domain.model.AnomalyFeatures;
import com.fintech.reconciliation.domain.model.AnomalyScoreRecord;
import com.fintech.reconciliation.domain.model.AnomalyTransferDetails;
import com.fintech.reconciliation.domain.model.BankCode;

import jakarta.persistence.Column;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "anomaly_scores")
public class AnomalyScoreEntity {

    @Id
    private UUID id;

    @Column(name = "run_id", nullable = false)
    private UUID runId;

    @Column(name = "transfer_id", nullable = false)
    private UUID transferId;

    @Column(name = "correlation_id", nullable = false)
    private UUID correlationId;

    @Column(name = "anomaly_score", nullable = false)
    private double anomalyScore;

    @Column(name = "model_version", nullable = false, length = 100)
    private String modelVersion;

    @Column(name = "is_anomaly", nullable = false)
    private boolean anomaly;

    @Column(name = "scored_at", nullable = false)
    private Instant scoredAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_bank", length = 20)
    private BankCode sourceBank;

    @Enumerated(EnumType.STRING)
    @Column(name = "destination_bank", length = 20)
    private BankCode destinationBank;

    @Column(name = "from_account_id")
    private UUID fromAccountId;

    @Column(name = "to_account_id")
    private UUID toAccountId;

    @Column(name = "transfer_amount", precision = 19, scale = 4)
    private BigDecimal transferAmount;

    @Column(name = "transfer_currency", length = 3)
    private String transferCurrency;

    @Column(name = "transfer_status", length = 30)
    private String transferStatus;

    @Column(name = "transfer_started_at")
    private Instant transferStartedAt;

    @Column(name = "transfer_debit_requested_at")
    private Instant transferDebitRequestedAt;

    @Column(name = "transfer_debit_completed_at")
    private Instant transferDebitCompletedAt;

    @Column(name = "transfer_credit_requested_at")
    private Instant transferCreditRequestedAt;

    @Column(name = "transfer_credit_completed_at")
    private Instant transferCreditCompletedAt;

    @Column(name = "transfer_completed_at")
    private Instant transferCompletedAt;

    @Column(name = "feature_amount", precision = 19, scale = 4)
    private BigDecimal featureAmount;

    @Column(name = "feature_transaction_duration_ms")
    private Long featureTransactionDurationMs;

    @Column(name = "feature_debit_processing_time_ms")
    private Long featureDebitProcessingTimeMs;

    @Column(name = "feature_credit_processing_time_ms")
    private Long featureCreditProcessingTimeMs;

    @Column(name = "feature_transactions_last_10min")
    private Integer featureTransactionsLast10min;

    @Column(name = "feature_transactions_last_1h")
    private Integer featureTransactionsLast1h;

    @Column(name = "anomaly_score_threshold")
    private Double anomalyScoreThreshold;

    protected AnomalyScoreEntity() {
        // Required by JPA.
    }

    public static AnomalyScoreEntity from(UUID runId, AnomalyScoreRecord record) {

        AnomalyScoreEntity entity = new AnomalyScoreEntity();

        entity.id = UUID.randomUUID();
        entity.runId = runId;
        entity.transferId = record.transferId();
        entity.correlationId = record.correlationId();
        entity.anomalyScore = record.anomalyScore();
        entity.modelVersion = record.modelVersion();
        entity.anomaly = record.isAnomaly();
        entity.scoredAt = record.scoredAt();

        AnomalyTransferDetails details = record.transferDetails();

        if (details != null) {
            entity.sourceBank = details.sourceBank();
            entity.destinationBank = details.destinationBank();
            entity.fromAccountId = details.fromAccountId();
            entity.toAccountId = details.toAccountId();
            entity.transferAmount = details.amount();
            entity.transferCurrency = details.currency();
            entity.transferStatus = details.transferStatus();
            entity.transferStartedAt = details.startedAt();
            entity.transferDebitRequestedAt = details.debitRequestedAt();
            entity.transferDebitCompletedAt = details.debitCompletedAt();
            entity.transferCreditRequestedAt = details.creditRequestedAt();
            entity.transferCreditCompletedAt = details.creditCompletedAt();
            entity.transferCompletedAt = details.completedAt();
        }

        AnomalyFeatures features = record.features();

        if (features != null) {
            entity.featureAmount = features.amount();
            entity.featureTransactionDurationMs = features.transactionDurationMs();
            entity.featureDebitProcessingTimeMs = features.debitProcessingTime();
            entity.featureCreditProcessingTimeMs = features.creditProcessingTime();
            entity.featureTransactionsLast10min = features.transactionsLast10min();
            entity.featureTransactionsLast1h = features.transactionsLast1h();
        }

        entity.anomalyScoreThreshold = record.anomalyScoreThreshold();

        return entity;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRunId() {
        return runId;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public UUID getCorrelationId() {
        return correlationId;
    }

    public double getAnomalyScore() {
        return anomalyScore;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public boolean isAnomaly() {
        return anomaly;
    }

    public Instant getScoredAt() {
        return scoredAt;
    }

    public BankCode getSourceBank() {
        return sourceBank;
    }

    public BankCode getDestinationBank() {
        return destinationBank;
    }

    public UUID getFromAccountId() {
        return fromAccountId;
    }

    public UUID getToAccountId() {
        return toAccountId;
    }

    public BigDecimal getTransferAmount() {
        return transferAmount;
    }

    public String getTransferCurrency() {
        return transferCurrency;
    }

    public String getTransferStatus() {
        return transferStatus;
    }

    public Instant getTransferStartedAt() {
        return transferStartedAt;
    }

    public Instant getTransferDebitRequestedAt() {
        return transferDebitRequestedAt;
    }

    public Instant getTransferDebitCompletedAt() {
        return transferDebitCompletedAt;
    }

    public Instant getTransferCreditRequestedAt() {
        return transferCreditRequestedAt;
    }

    public Instant getTransferCreditCompletedAt() {
        return transferCreditCompletedAt;
    }

    public Instant getTransferCompletedAt() {
        return transferCompletedAt;
    }

    public BigDecimal getFeatureAmount() {
        return featureAmount;
    }

    public Long getFeatureTransactionDurationMs() {
        return featureTransactionDurationMs;
    }

    public Long getFeatureDebitProcessingTimeMs() {
        return featureDebitProcessingTimeMs;
    }

    public Long getFeatureCreditProcessingTimeMs() {
        return featureCreditProcessingTimeMs;
    }

    public Integer getFeatureTransactionsLast10min() {
        return featureTransactionsLast10min;
    }

    public Integer getFeatureTransactionsLast1h() {
        return featureTransactionsLast1h;
    }

    public Double getAnomalyScoreThreshold() {
        return anomalyScoreThreshold;
    }

    public AnomalyTransferDetails getTransferDetails() {
        if (sourceBank == null) {
            return null;
        }

        return new AnomalyTransferDetails(
                sourceBank,
                destinationBank,
                fromAccountId,
                toAccountId,
                transferAmount,
                transferCurrency,
                transferStatus,
                transferStartedAt,
                transferDebitRequestedAt,
                transferDebitCompletedAt,
                transferCreditRequestedAt,
                transferCreditCompletedAt,
                transferCompletedAt);
    }

    public AnomalyFeatures getFeatures() {
        if (featureAmount == null
                || featureTransactionDurationMs == null
                || featureDebitProcessingTimeMs == null
                || featureCreditProcessingTimeMs == null
                || featureTransactionsLast10min == null
                || featureTransactionsLast1h == null) {
            return null;
        }

        return new AnomalyFeatures(
                featureAmount,
                featureTransactionDurationMs,
                featureDebitProcessingTimeMs,
                featureCreditProcessingTimeMs,
                featureTransactionsLast10min,
                featureTransactionsLast1h);
    }
}

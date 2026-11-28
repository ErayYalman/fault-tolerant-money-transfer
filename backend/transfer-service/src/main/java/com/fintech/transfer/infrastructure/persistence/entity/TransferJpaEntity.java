package com.fintech.transfer.infrastructure.persistence.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.fintech.transfer.domain.model.BankCode;
import com.fintech.transfer.domain.model.TransferStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "transfers")
public class TransferJpaEntity {

    @Id
    private UUID id;

    @Column(name = "correlation_id", nullable = false, unique = true)
    private UUID correlationId;

    @Column(name = "from_account_id", nullable = false)
    private UUID fromAccountId;

    @Column(name = "to_account_id", nullable = false)
    private UUID toAccountId;

    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private TransferStatus status;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "debit_requested_at")
    private Instant debitRequestedAt;

    @Column(name = "debit_completed_at")
    private Instant debitCompletedAt;

    @Column(name = "credit_requested_at")
    private Instant creditRequestedAt;

    @Column(name = "credit_completed_at")
    private Instant creditCompletedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "owner_subject", nullable = false, length = 255)
    private String ownerSubject;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_bank", nullable = false, length = 20)
    private BankCode sourceBank;

    @Enumerated(EnumType.STRING)
    @Column(name = "destination_bank", nullable = false, length = 20)
    private BankCode destinationBank;

    @Column(name = "request_fingerprint", length = 64)
    private String requestFingerprint;

    public TransferJpaEntity() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getCorrelationId() {
        return correlationId;
    }

    public void setCorrelationId(UUID correlationId) {
        this.correlationId = correlationId;
    }

    public UUID getFromAccountId() {
        return fromAccountId;
    }

    public void setFromAccountId(UUID fromAccountId) {
        this.fromAccountId = fromAccountId;
    }

    public UUID getToAccountId() {
        return toAccountId;
    }

    public void setToAccountId(UUID toAccountId) {
        this.toAccountId = toAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public void setStatus(TransferStatus status) {
        this.status = status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public void setFailureReason(String failureReason) {
        this.failureReason = failureReason;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getDebitRequestedAt() {
        return debitRequestedAt;
    }

    public void setDebitRequestedAt(Instant debitRequestedAt) {
        this.debitRequestedAt = debitRequestedAt;
    }

    public Instant getDebitCompletedAt() {
        return debitCompletedAt;
    }

    public void setDebitCompletedAt(Instant debitCompletedAt) {
        this.debitCompletedAt = debitCompletedAt;
    }

    public Instant getCreditRequestedAt() {
        return creditRequestedAt;
    }

    public void setCreditRequestedAt(Instant creditRequestedAt) {
        this.creditRequestedAt = creditRequestedAt;
    }

    public Instant getCreditCompletedAt() {
        return creditCompletedAt;
    }

    public void setCreditCompletedAt(Instant creditCompletedAt) {
        this.creditCompletedAt = creditCompletedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getOwnerSubject() {
        return ownerSubject;
    }

    public void setOwnerSubject(String ownerSubject) {
        this.ownerSubject = ownerSubject;
    }

    public BankCode getSourceBank() {
        return sourceBank;
    }

    public void setSourceBank(BankCode sourceBank) {
        this.sourceBank = sourceBank;
    }

    public BankCode getDestinationBank() {
        return destinationBank;
    }

    public void setDestinationBank(BankCode destinationBank) {
        this.destinationBank = destinationBank;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public void setRequestFingerprint(String requestFingerprint) {
        this.requestFingerprint = requestFingerprint;
    }
}
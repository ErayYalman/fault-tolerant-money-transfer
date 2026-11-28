package com.fintech.payment.a.infrastructure.persistence.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(
        name = "account_openings",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_account_openings_owner_idempotency",
                        columnNames = {"owner_subject", "idempotency_key"}
                ),
                @UniqueConstraint(
                        name = "uq_account_openings_account",
                        columnNames = "account_id"
                )
        }
)
public class AccountOpeningJpaEntity {

    @Id
    private UUID id;

    @Column(name = "owner_subject", nullable = false, length = 255)
    private String ownerSubject;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_fingerprint", nullable = false, length = 64)
    private String requestFingerprint;

    @Column(name = "account_id", nullable = false, unique = true)
    private UUID accountId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AccountOpeningJpaEntity() {
    }

    public AccountOpeningJpaEntity(
            UUID id,
            String ownerSubject,
            String idempotencyKey,
            String requestFingerprint,
            UUID accountId,
            Instant createdAt) {

        this.id = id;
        this.ownerSubject = ownerSubject;
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
        this.accountId = accountId;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getOwnerSubject() {
        return ownerSubject;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

package com.fintech.payment.b.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record AccountOpening(
        UUID id,
        String ownerSubject,
        String idempotencyKey,
        String requestFingerprint,
        UUID accountId,
        Instant createdAt
) {
    public AccountOpening {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(ownerSubject, "ownerSubject must not be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
        Objects.requireNonNull(requestFingerprint, "requestFingerprint must not be null");
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
    }
}

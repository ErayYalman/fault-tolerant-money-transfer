package com.fintech.payment.b.infrastructure.persistence.mapper;

import com.fintech.payment.b.domain.model.InternalTransfer;
import com.fintech.payment.b.infrastructure.persistence.entity.InternalTransferJpaEntity;

import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class InternalTransferPersistenceMapper {

    public InternalTransferJpaEntity toEntity(InternalTransfer transfer) {
        return new InternalTransferJpaEntity(
                transfer.id(),
                transfer.correlationId(),
                transfer.ownerSubject(),
                transfer.fromAccountId(),
                transfer.toAccountId(),
                transfer.amount(),
                transfer.currency(),
                transfer.idempotencyKey(),
                transfer.requestFingerprint(),
                transfer.createdAt()
        );
    }

    public InternalTransfer toDomain(InternalTransferJpaEntity entity) {
        return new InternalTransfer(
                entity.getId(),
                entity.getCorrelationId(),
                entity.getOwnerSubject(),
                entity.getFromAccountId(),
                entity.getToAccountId(),
                entity.getAmount(),
                entity.getCurrency(),
                entity.getIdempotencyKey(),
                entity.getRequestFingerprint(),
                entity.getCreatedAt()
        );
    }
}

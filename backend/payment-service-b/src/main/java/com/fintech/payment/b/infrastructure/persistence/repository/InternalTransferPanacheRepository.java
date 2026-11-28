package com.fintech.payment.b.infrastructure.persistence.repository;

import com.fintech.payment.b.infrastructure.persistence.entity.InternalTransferJpaEntity;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class InternalTransferPanacheRepository
        implements PanacheRepositoryBase<InternalTransferJpaEntity, UUID> {

    public Optional<InternalTransferJpaEntity> findByOwnerSubjectAndIdempotencyKey(
            String ownerSubject,
            String idempotencyKey
    ) {
        return find(
                "ownerSubject = ?1 and idempotencyKey = ?2",
                ownerSubject,
                idempotencyKey
        ).firstResultOptional();
    }
}

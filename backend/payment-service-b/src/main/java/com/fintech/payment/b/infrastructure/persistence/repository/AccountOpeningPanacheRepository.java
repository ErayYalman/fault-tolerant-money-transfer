package com.fintech.payment.b.infrastructure.persistence.repository;

import java.util.Optional;
import java.util.UUID;

import com.fintech.payment.b.infrastructure.persistence.entity.AccountOpeningJpaEntity;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class AccountOpeningPanacheRepository
        implements PanacheRepositoryBase<AccountOpeningJpaEntity, UUID> {

    public Optional<AccountOpeningJpaEntity> findByOwnerSubjectAndIdempotencyKey(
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

package com.fintech.payment.a.infrastructure.persistence.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fintech.payment.a.infrastructure.persistence.entity.AccountOpeningJpaEntity;

public interface AccountOpeningJpaRepository
        extends JpaRepository<AccountOpeningJpaEntity, UUID> {

    Optional<AccountOpeningJpaEntity>
    findByOwnerSubjectAndIdempotencyKey(
            String ownerSubject,
            String idempotencyKey);
}

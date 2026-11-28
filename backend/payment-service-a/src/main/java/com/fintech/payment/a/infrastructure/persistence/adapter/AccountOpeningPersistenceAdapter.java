package com.fintech.payment.a.infrastructure.persistence.adapter;

import java.util.Optional;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fintech.payment.a.domain.model.AccountOpening;
import com.fintech.payment.a.domain.port.out.AccountOpeningRepository;
import com.fintech.payment.a.infrastructure.persistence.entity.AccountOpeningJpaEntity;
import com.fintech.payment.a.infrastructure.persistence.repository.AccountOpeningJpaRepository;

@Repository
public class AccountOpeningPersistenceAdapter
        implements AccountOpeningRepository {

    private final AccountOpeningJpaRepository repository;

    public AccountOpeningPersistenceAdapter(
            AccountOpeningJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AccountOpening> findByOwnerSubjectAndIdempotencyKey(
            String ownerSubject,
            String idempotencyKey) {

        return repository.findByOwnerSubjectAndIdempotencyKey(
                ownerSubject,
                idempotencyKey)
                .map(this::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public AccountOpening save(AccountOpening accountOpening) {

        AccountOpeningJpaEntity entity = new AccountOpeningJpaEntity(
                accountOpening.id(),
                accountOpening.ownerSubject(),
                accountOpening.idempotencyKey(),
                accountOpening.requestFingerprint(),
                accountOpening.accountId(),
                accountOpening.createdAt());

        return toDomain(repository.saveAndFlush(entity));
    }

    private AccountOpening toDomain(AccountOpeningJpaEntity entity) {
        return new AccountOpening(
                entity.getId(),
                entity.getOwnerSubject(),
                entity.getIdempotencyKey(),
                entity.getRequestFingerprint(),
                entity.getAccountId(),
                entity.getCreatedAt());
    }
}

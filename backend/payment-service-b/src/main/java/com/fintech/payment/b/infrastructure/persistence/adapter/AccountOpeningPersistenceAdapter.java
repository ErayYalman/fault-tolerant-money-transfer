package com.fintech.payment.b.infrastructure.persistence.adapter;

import java.util.Optional;

import com.fintech.payment.b.domain.model.AccountOpening;
import com.fintech.payment.b.domain.port.out.AccountOpeningRepository;
import com.fintech.payment.b.infrastructure.persistence.entity.AccountOpeningJpaEntity;
import com.fintech.payment.b.infrastructure.persistence.repository.AccountOpeningPanacheRepository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class AccountOpeningPersistenceAdapter
        implements AccountOpeningRepository {

    private final AccountOpeningPanacheRepository repository;

    public AccountOpeningPersistenceAdapter(
            AccountOpeningPanacheRepository repository
    ) {
        this.repository = repository;
    }

    @Override
    @Transactional(Transactional.TxType.SUPPORTS)
    public Optional<AccountOpening> findByOwnerSubjectAndIdempotencyKey(
            String ownerSubject,
            String idempotencyKey
    ) {
        return repository.findByOwnerSubjectAndIdempotencyKey(
                ownerSubject,
                idempotencyKey
        ).map(this::toDomain);
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public AccountOpening save(AccountOpening accountOpening) {

        AccountOpeningJpaEntity entity = new AccountOpeningJpaEntity(
                accountOpening.id(),
                accountOpening.ownerSubject(),
                accountOpening.idempotencyKey(),
                accountOpening.requestFingerprint(),
                accountOpening.accountId(),
                accountOpening.createdAt()
        );

        repository.persistAndFlush(entity);

        return toDomain(entity);
    }

    private AccountOpening toDomain(AccountOpeningJpaEntity entity) {
        return new AccountOpening(
                entity.getId(),
                entity.getOwnerSubject(),
                entity.getIdempotencyKey(),
                entity.getRequestFingerprint(),
                entity.getAccountId(),
                entity.getCreatedAt()
        );
    }
}

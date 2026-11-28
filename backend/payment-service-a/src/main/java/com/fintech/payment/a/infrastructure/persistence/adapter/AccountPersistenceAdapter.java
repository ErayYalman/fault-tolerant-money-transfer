package com.fintech.payment.a.infrastructure.persistence.adapter;

import com.fintech.payment.a.domain.model.Account;
import com.fintech.payment.a.domain.model.AccountPage;
import com.fintech.payment.a.domain.port.out.AccountRepository;
import com.fintech.payment.a.infrastructure.persistence.entity.AccountJpaEntity;
import com.fintech.payment.a.infrastructure.persistence.mapper.AccountPersistenceMapper;
import com.fintech.payment.a.infrastructure.persistence.repository.AccountJpaRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AccountPersistenceAdapter implements AccountRepository {

    private final AccountJpaRepository repository;
    private final AccountPersistenceMapper mapper;

    public AccountPersistenceAdapter(
            AccountJpaRepository repository,
            AccountPersistenceMapper mapper
    ) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    public Optional<Account> findById(UUID accountId) {
        return repository.findById(accountId)
                .map(mapper::toDomain);
    }

    @Override
    public Optional<Account> findByAccountNumber(String accountNumber) {
        return repository.findByAccountNumber(accountNumber)
                .map(mapper::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Account> findAllByIdsForUpdate(
            List<UUID> accountIds) {

        Objects.requireNonNull(
                accountIds,
                "accountIds must not be null");

        List<UUID> distinctAccountIds = accountIds.stream()
                .map(id -> Objects.requireNonNull(
                        id,
                        "account ID must not be null"))
                .distinct()
                .toList();

        if (distinctAccountIds.isEmpty()) {
            return List.of();
        }

        return repository.findAllByIdsForUpdate(distinctAccountIds)
                .stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void update(Account account) {
        AccountJpaEntity entity = repository.findById(account.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Account disappeared during transaction"
                ));

        if (entity.getVersion() == null
                || entity.getVersion().longValue() != account.getVersion()) {
            throw new OptimisticLockingFailureException(
                    "Account version changed before update"
            );
        }

        entity.setBalance(account.getBalance());
        entity.setUpdatedAt(account.getUpdatedAt());

        /*
         * Entity mevcut transaction içinde managed durumda.
         * Hibernate dirty checking ve @Version kontrolünü commit/flush
         * sırasında uygulayacak; ayrıca save() çağırmaya gerek yok.
         */
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Account save(Account account) {
        AccountJpaEntity entity = mapper.toEntity(account);

        AccountJpaEntity savedEntity =
                repository.saveAndFlush(entity);

        return mapper.toDomain(savedEntity);
    }

    @Override
    @Transactional(readOnly = true)
    public AccountPage findAllByOwnerSubject(
            String ownerSubject,
            int page,
            int size) {

        Page<AccountJpaEntity> accountPage =
                repository.findByOwnerSubjectOrderByAccountNumberAscIdAsc(
                        ownerSubject,
                        PageRequest.of(page, size)
                );

        return new AccountPage(
                accountPage.getContent()
                        .stream()
                        .map(mapper::toDomain)
                        .toList(),
                accountPage.getNumber(),
                accountPage.getSize(),
                accountPage.getTotalElements(),
                accountPage.getTotalPages()
        );
    }
}
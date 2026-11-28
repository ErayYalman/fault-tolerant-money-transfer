package com.fintech.payment.b.infrastructure.persistence.adapter;

import com.fintech.payment.b.domain.model.InternalTransfer;
import com.fintech.payment.b.domain.port.out.InternalTransferRepository;
import com.fintech.payment.b.infrastructure.persistence.mapper.InternalTransferPersistenceMapper;
import com.fintech.payment.b.infrastructure.persistence.repository.InternalTransferPanacheRepository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
public class InternalTransferPersistenceAdapter
        implements InternalTransferRepository {

    private final InternalTransferPanacheRepository repository;
    private final InternalTransferPersistenceMapper mapper;

    public InternalTransferPersistenceAdapter(
            InternalTransferPanacheRepository repository,
            InternalTransferPersistenceMapper mapper
    ) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public InternalTransfer save(InternalTransfer transfer) {
        Objects.requireNonNull(transfer, "transfer must not be null");

        repository.persist(mapper.toEntity(transfer));

        return transfer;
    }

    @Override
    @Transactional(Transactional.TxType.SUPPORTS)
    public Optional<InternalTransfer> findByOwnerSubjectAndIdempotencyKey(
            String ownerSubject,
            String idempotencyKey
    ) {
        Objects.requireNonNull(ownerSubject, "ownerSubject must not be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");

        return repository.findByOwnerSubjectAndIdempotencyKey(
                ownerSubject,
                idempotencyKey
        ).map(mapper::toDomain);
    }
}

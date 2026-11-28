package com.fintech.payment.b.infrastructure.persistence.adapter;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.fintech.payment.b.domain.model.LedgerEntry;
import com.fintech.payment.b.domain.model.LedgerEntryPage;
import com.fintech.payment.b.domain.model.LedgerEntryType;
import com.fintech.payment.b.domain.port.out.LedgerEntryRepository;
import com.fintech.payment.b.infrastructure.persistence.mapper.LedgerEntryPersistenceMapper;
import com.fintech.payment.b.infrastructure.persistence.repository.LedgerEntryPanacheRepository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class LedgerEntryPersistenceAdapter implements LedgerEntryRepository {

    private final LedgerEntryPanacheRepository repository;
    private final LedgerEntryPersistenceMapper mapper;

    public LedgerEntryPersistenceAdapter(LedgerEntryPanacheRepository repository, LedgerEntryPersistenceMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void save(LedgerEntry entry) {
        Objects.requireNonNull(entry, "entry must not be null");

        repository.persist(mapper.toEntity(entry));
    }

    @Override
    public List<LedgerEntry> findByCreatedAtRange(
            Instant fromInclusive,
            Instant toExclusive,
            int page,
            int size) {

        return repository.findByCreatedAtRange(
                fromInclusive,
                toExclusive,
                page,
                size)
                .stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    @Transactional(Transactional.TxType.SUPPORTS)
    public LedgerEntryPage findPageByAccountId(
            UUID accountId,
            int page,
            int size
    ) {
        List<LedgerEntry> entries =
                repository.findPageByAccountId(accountId, page, size)
                        .stream()
                        .map(mapper::toDomain)
                        .toList();

        long totalElements = repository.countByAccountId(accountId);

        int totalPages = totalElements == 0
                ? 0
                : (int) ((totalElements + size - 1) / size);

        return new LedgerEntryPage(
                entries,
                page,
                size,
                totalElements,
                totalPages
        );
    }

    @Override
    public Optional<LedgerEntry> findByCorrelationIdAndEntryType(
            UUID correlationId,
            LedgerEntryType entryType) {
        return repository.findByCorrelationIdAndEntryType(
                correlationId,
                entryType
        ).map(mapper::toDomain);
    }
}
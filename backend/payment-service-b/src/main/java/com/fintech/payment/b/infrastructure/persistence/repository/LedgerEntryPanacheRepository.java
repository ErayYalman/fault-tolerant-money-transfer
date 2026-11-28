package com.fintech.payment.b.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.fintech.payment.b.domain.model.LedgerEntryType;
import com.fintech.payment.b.infrastructure.persistence.entity.LedgerEntryJpaEntity;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class LedgerEntryPanacheRepository
        implements PanacheRepositoryBase<LedgerEntryJpaEntity, UUID> {

    public List<LedgerEntryJpaEntity> findByCreatedAtRange(
            Instant fromInclusive,
            Instant toExclusive,
            int page,
            int size) {

        return find(
                "createdAt >= ?1 and createdAt < ?2 "
                        + "order by createdAt asc, id asc",
                fromInclusive,
                toExclusive)
                .page(Page.of(page, size))
                .list();
    }

    public List<LedgerEntryJpaEntity> findPageByAccountId(
            UUID accountId,
            int page,
            int size
    ) {
        return find(
                "accountId = ?1 order by createdAt desc, id desc",
                accountId
        )
                .page(Page.of(page, size))
                .list();
    }

    public long countByAccountId(UUID accountId) {
        return count("accountId = ?1", accountId);
    }

    public Optional<LedgerEntryJpaEntity> findByCorrelationIdAndEntryType(
            UUID correlationId,
            LedgerEntryType entryType) {
        return find(
                "correlationId = ?1 and entryType = ?2",
                correlationId,
                entryType
        ).firstResultOptional();
    }
}
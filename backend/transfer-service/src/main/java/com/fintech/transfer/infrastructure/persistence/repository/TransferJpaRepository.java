package com.fintech.transfer.infrastructure.persistence.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.fintech.transfer.domain.model.TransferStatus;
import com.fintech.transfer.infrastructure.persistence.entity.TransferJpaEntity;
import com.fintech.transfer.infrastructure.persistence.projection.TransferDailySummaryProjection;

public interface TransferJpaRepository
        extends JpaRepository<TransferJpaEntity, UUID> {

    Optional<TransferJpaEntity> findByIdempotencyKey(
            String idempotencyKey);

    Optional<TransferJpaEntity> findByCorrelationId(
            UUID correlationId);

    @Query("""
            SELECT t
            FROM TransferJpaEntity t
            WHERE
                (t.createdAt >= :fromInclusive
                    AND t.createdAt < :toExclusive)
                OR (t.updatedAt >= :fromInclusive
                    AND t.updatedAt < :toExclusive)
                OR (t.startedAt >= :fromInclusive
                    AND t.startedAt < :toExclusive)
                OR (t.debitRequestedAt >= :fromInclusive
                    AND t.debitRequestedAt < :toExclusive)
                OR (t.debitCompletedAt >= :fromInclusive
                    AND t.debitCompletedAt < :toExclusive)
                OR (t.creditRequestedAt >= :fromInclusive
                    AND t.creditRequestedAt < :toExclusive)
                OR (t.creditCompletedAt >= :fromInclusive
                    AND t.creditCompletedAt < :toExclusive)
                OR (t.completedAt >= :fromInclusive
                    AND t.completedAt < :toExclusive)
            ORDER BY t.createdAt ASC, t.id ASC
            """)
    List<TransferJpaEntity> findByLifecycleRange(
            @Param("fromInclusive") Instant fromInclusive,
            @Param("toExclusive") Instant toExclusive,
            Pageable pageable);

    Optional<TransferJpaEntity> findByOwnerSubjectAndIdempotencyKey(
            String ownerSubject,
            String idempotencyKey);

    Optional<TransferJpaEntity> findByIdAndOwnerSubject(
            UUID id,
            String ownerSubject);

    Page<TransferJpaEntity> findByOwnerSubjectOrderByCreatedAtDescIdDesc(
            String ownerSubject,
            Pageable pageable);

    @Query(value = """
            SELECT
                CAST(
                    t.created_at AT TIME ZONE 'Europe/Istanbul'
                    AS DATE
                ) AS "transferDate",

                COUNT(*) AS "totalTransfers",

                COUNT(*) FILTER (
                    WHERE t.status = 'COMPLETED'
                ) AS "completedTransfers",

                COUNT(*) FILTER (
                    WHERE t.status IN (
                        'DEBIT_FAILED',
                        'CREDIT_FAILED',
                        'COMPENSATED'
                    )
                ) AS "unsuccessfulTransfers",

                COUNT(*) FILTER (
                    WHERE t.status NOT IN (
                        'COMPLETED',
                        'DEBIT_FAILED',
                        'CREDIT_FAILED',
                        'COMPENSATED'
                    )
                ) AS "inProgressTransfers"

            FROM transfers t

            WHERE t.owner_subject = :ownerSubject
              AND t.created_at >= :fromInclusive
              AND t.created_at < :toExclusive

            GROUP BY CAST(
                t.created_at AT TIME ZONE 'Europe/Istanbul'
                AS DATE
            )

            ORDER BY "transferDate"
            """, nativeQuery = true)
    List<TransferDailySummaryProjection> findDailySummaryByOwnerSubject(
            @Param("ownerSubject") String ownerSubject,
            @Param("fromInclusive") Instant fromInclusive,
            @Param("toExclusive") Instant toExclusive);

    long countByStatus(TransferStatus status);

    @Query(value = """
            SELECT AVG(EXTRACT(EPOCH FROM (completed_at - started_at)))
            FROM transfers
            WHERE status = :status
              AND started_at IS NOT NULL
              AND completed_at IS NOT NULL
            """, nativeQuery = true)
    Double findAverageDurationSecondsByStatus(
            @Param("status") String status);
}
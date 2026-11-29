package com.fintech.transfer.infrastructure.persistence.adapter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import com.fintech.transfer.domain.model.Transfer;
import com.fintech.transfer.domain.model.TransferDailySummary;
import com.fintech.transfer.domain.model.TransferPage;
import com.fintech.transfer.domain.port.out.TransferRepository;
import com.fintech.transfer.infrastructure.persistence.entity.TransferJpaEntity;
import com.fintech.transfer.infrastructure.persistence.mapper.TransferPersistenceMapper;
import com.fintech.transfer.infrastructure.persistence.projection.TransferDailySummaryProjection;
import com.fintech.transfer.infrastructure.persistence.repository.TransferJpaRepository;

@Repository
public class TransferPersistenceAdapter implements TransferRepository {

        private final TransferJpaRepository repository;
        private final TransferPersistenceMapper mapper;

        public TransferPersistenceAdapter(
                        TransferJpaRepository repository,
                        TransferPersistenceMapper mapper) {
                this.repository = repository;
                this.mapper = mapper;
        }

        @Override
        public Transfer save(Transfer transfer) {
                return mapper.toDomain(
                                repository.save(
                                                mapper.toEntity(transfer)));
        }

        @Override
        public Optional<Transfer> findById(UUID transferId) {
                return repository.findById(transferId)
                                .map(mapper::toDomain);
        }

        @Override
        public Optional<Transfer> findByCorrelationId(UUID correlationId) {
                return repository.findByCorrelationId(correlationId)
                                .map(mapper::toDomain);
        }

        @Override
        public List<Transfer> findByLifecycleRange(
                        Instant fromInclusive,
                        Instant toExclusive,
                        int page,
                        int size) {

                return repository.findByLifecycleRange(
                                fromInclusive,
                                toExclusive,
                                PageRequest.of(page, size))
                                .stream()
                                .map(mapper::toDomain)
                                .toList();
        }

        @Override
        public Optional<Transfer> findByOwnerSubjectAndIdempotencyKey(
                        String ownerSubject,
                        String idempotencyKey) {
                return repository
                                .findByOwnerSubjectAndIdempotencyKey(ownerSubject, idempotencyKey)
                                .map(mapper::toDomain);
        }

        @Override
        public Optional<Transfer> findByIdAndOwnerSubject(
                        UUID transferId,
                        String ownerSubject) {
                return repository
                                .findByIdAndOwnerSubject(transferId, ownerSubject)
                                .map(mapper::toDomain);
        }

        @Override
        public TransferPage findAllByOwnerSubject(
                        String ownerSubject,
                        int page,
                        int size) {

                Page<TransferJpaEntity> transferPage =
                                repository.findByOwnerSubjectOrderByCreatedAtDescIdDesc(
                                                ownerSubject,
                                                PageRequest.of(page, size));

                return new TransferPage(
                                transferPage.getContent()
                                                .stream()
                                                .map(mapper::toDomain)
                                                .toList(),
                                transferPage.getNumber(),
                                transferPage.getSize(),
                                transferPage.getTotalElements(),
                                transferPage.getTotalPages());
        }

        @Override
        public List<TransferDailySummary> findDailySummaryByOwnerSubject(
                        String ownerSubject,
                        Instant fromInclusive,
                        Instant toExclusive) {

                return repository.findDailySummaryByOwnerSubject(
                                ownerSubject,
                                fromInclusive,
                                toExclusive)
                        .stream()
                        .map(item -> new TransferDailySummary(
                                        item.getTransferDate(),
                                        item.getTotalTransfers(),
                                        item.getCompletedTransfers(),
                                        item.getUnsuccessfulTransfers(),
                                        item.getInProgressTransfers()))
                        .toList();
        }
}
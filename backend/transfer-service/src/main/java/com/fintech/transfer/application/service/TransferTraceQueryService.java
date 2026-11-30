package com.fintech.transfer.application.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fintech.transfer.application.model.TransferTraceSnapshot;
import com.fintech.transfer.application.port.out.TransferOutboxTraceStore;
import com.fintech.transfer.domain.exception.TransferNotFoundException;
import com.fintech.transfer.domain.model.SagaState;
import com.fintech.transfer.domain.model.Transfer;
import com.fintech.transfer.domain.port.out.SagaStateRepository;
import com.fintech.transfer.domain.port.out.TransferRepository;

@Service
public class TransferTraceQueryService {

    private final TransferRepository transferRepository;
    private final SagaStateRepository sagaStateRepository;
    private final TransferOutboxTraceStore outboxTraceStore;

    public TransferTraceQueryService(
            TransferRepository transferRepository,
            SagaStateRepository sagaStateRepository,
            TransferOutboxTraceStore outboxTraceStore) {

        this.transferRepository = transferRepository;
        this.sagaStateRepository = sagaStateRepository;
        this.outboxTraceStore = outboxTraceStore;
    }

    @Transactional(readOnly = true)
    public TransferTraceSnapshot getTrace(UUID transferId) {

        Transfer transfer = transferRepository.findById(transferId)
                .orElseThrow(
                        () -> new TransferNotFoundException(transferId));

        SagaState sagaState = sagaStateRepository
                .findByTransferId(transferId)
                .orElse(null);

        return new TransferTraceSnapshot(
                transfer,
                sagaState,
                outboxTraceStore.findTransferEvents(transferId));
    }
}

package com.fintech.transfer.application.model;

import java.util.List;

import com.fintech.transfer.application.messaging.TransferOutboxTraceEntry;
import com.fintech.transfer.domain.model.SagaState;
import com.fintech.transfer.domain.model.Transfer;

public record TransferTraceSnapshot(
        Transfer transfer,
        SagaState sagaState,
        List<TransferOutboxTraceEntry> outboxEvents) {

    public TransferTraceSnapshot {
        outboxEvents = List.copyOf(outboxEvents);
    }
}

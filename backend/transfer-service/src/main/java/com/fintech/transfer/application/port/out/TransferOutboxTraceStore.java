package com.fintech.transfer.application.port.out;

import java.util.List;
import java.util.UUID;

import com.fintech.transfer.application.messaging.TransferOutboxTraceEntry;

public interface TransferOutboxTraceStore {

    List<TransferOutboxTraceEntry> findTransferEvents(UUID transferId);
}

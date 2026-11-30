package com.fintech.transfer.application.messaging;

import java.time.Instant;
import java.util.UUID;

public record TransferOutboxTraceEntry(
        UUID eventId,
        String eventType,
        String status,
        Instant createdAt,
        Instant publishedAt) {
}

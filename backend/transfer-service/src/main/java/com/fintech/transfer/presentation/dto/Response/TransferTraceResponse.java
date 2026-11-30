package com.fintech.transfer.presentation.dto.Response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import com.fintech.transfer.application.messaging.TransferOutboxTraceEntry;
import com.fintech.transfer.application.model.TransferTraceSnapshot;
import com.fintech.transfer.domain.model.BankCode;
import com.fintech.transfer.domain.model.SagaState;
import com.fintech.transfer.domain.model.SagaStep;
import com.fintech.transfer.domain.model.Transfer;
import com.fintech.transfer.domain.model.TransferStatus;

public record TransferTraceResponse(
        TransferSummary transfer,
        SagaSummary saga,
        List<LifecycleEvent> lifecycleEvents,
        List<OutboxEvent> outboxEvents) {

    public TransferTraceResponse {
        lifecycleEvents = List.copyOf(lifecycleEvents);
        outboxEvents = List.copyOf(outboxEvents);
    }

    public record TransferSummary(
            UUID transferId,
            UUID correlationId,
            BankCode sourceBank,
            BankCode destinationBank,
            BigDecimal amount,
            String currency,
            TransferStatus status,
            String failureReason,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record SagaSummary(
            SagaStep currentStep,
            Instant updatedAt) {
    }

    public record LifecycleEvent(
            String eventCode,
            String title,
            String description,
            Instant occurredAt) {
    }

    public record OutboxEvent(
            UUID eventId,
            String eventType,
            String status,
            Instant createdAt,
            Instant publishedAt) {
    }

    public static TransferTraceResponse from(
            TransferTraceSnapshot snapshot) {

        Transfer transfer = snapshot.transfer();

        TransferSummary transferSummary = new TransferSummary(
                transfer.getId(),
                transfer.getCorrelationId(),
                transfer.getSourceBank(),
                transfer.getDestinationBank(),
                transfer.getMoney().amount(),
                transfer.getMoney().currency(),
                transfer.getStatus(),
                transfer.getFailureReason(),
                transfer.getCreatedAt(),
                transfer.getUpdatedAt());

        SagaState sagaState = snapshot.sagaState();

        SagaSummary sagaSummary = sagaState == null
                ? null
                : new SagaSummary(
                        sagaState.getCurrentStep(),
                        sagaState.getUpdatedAt());

        List<LifecycleEvent> timeline = new ArrayList<>();

        addEvent(
                timeline,
                "TRANSFER_STARTED",
                "Transfer oluşturuldu",
                "Transfer ve Saga kayıtları oluşturuldu.",
                transfer.getStartedAt());

        addEvent(
                timeline,
                "DEBIT_REQUESTED",
                "Borçlandırma talep edildi",
                transfer.getSourceBank() + " hesabından tutar düşülmesi istendi.",
                transfer.getDebitRequestedAt());

        addEvent(
                timeline,
                "DEBIT_COMPLETED",
                "Borçlandırma tamamlandı",
                "Kaynak banka işlemi başarıyla tamamladı.",
                transfer.getDebitCompletedAt());

        addEvent(
                timeline,
                "CREDIT_REQUESTED",
                "Alacaklandırma talep edildi",
                transfer.getDestinationBank() + " hesabına tutar aktarılması istendi.",
                transfer.getCreditRequestedAt());

        if (transfer.getCreditCompletedAt() != null) {
            boolean completed =
                    transfer.getStatus() == TransferStatus.COMPLETED;

            addEvent(
                    timeline,
                    completed ? "TRANSFER_COMPLETED" : "CREDIT_COMPLETED",
                    completed ? "Transfer tamamlandı" : "Alacaklandırma tamamlandı",
                    "Hedef banka işlemi başarıyla tamamladı.",
                    transfer.getCreditCompletedAt());
        }

        if (transfer.getStatus() == TransferStatus.DEBIT_FAILED) {
            addEvent(
                    timeline,
                    "DEBIT_FAILED",
                    "Borçlandırma başarısız",
                    transfer.getFailureReason(),
                    transfer.getUpdatedAt());
        }

        if (transfer.getStatus() == TransferStatus.COMPENSATING) {
            addEvent(
                    timeline,
                    "COMPENSATION_REQUESTED",
                    "Telafi işlemi başlatıldı",
                    transfer.getFailureReason(),
                    transfer.getUpdatedAt());
        }

        if (transfer.getStatus() == TransferStatus.COMPENSATED) {
            addEvent(
                    timeline,
                    "COMPENSATION_COMPLETED",
                    "Telafi tamamlandı",
                    "Kaynak bankadaki borçlandırma geri alındı.",
                    transfer.getCompletedAt());
        }

        timeline.sort(
                Comparator.comparing(LifecycleEvent::occurredAt));

        List<OutboxEvent> outboxEvents = snapshot.outboxEvents()
                .stream()
                .map(TransferTraceResponse::toOutboxEvent)
                .toList();

        return new TransferTraceResponse(
                transferSummary,
                sagaSummary,
                timeline,
                outboxEvents);
    }

    private static void addEvent(
            List<LifecycleEvent> events,
            String code,
            String title,
            String description,
            Instant occurredAt) {

        if (occurredAt == null) {
            return;
        }

        events.add(new LifecycleEvent(
                code,
                title,
                description,
                occurredAt));
    }

    private static OutboxEvent toOutboxEvent(
            TransferOutboxTraceEntry entry) {

        return new OutboxEvent(
                entry.eventId(),
                entry.eventType(),
                entry.status(),
                entry.createdAt(),
                entry.publishedAt());
    }
}

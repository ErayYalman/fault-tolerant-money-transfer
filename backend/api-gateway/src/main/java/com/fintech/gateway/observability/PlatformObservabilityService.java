package com.fintech.gateway.observability;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.fintech.gateway.observability.PlatformObservabilityResponse.MetricQueryResult;
import com.fintech.gateway.observability.PlatformObservabilityResponse.SourceStatus;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class PlatformObservabilityService {

    private static final Map<String, String> QUERIES = Map.ofEntries(

            Map.entry(
                    "serviceHealth",
                    "up{job=~\"transfer-service|payment-service-a|payment-service-b|reconciliation-service|api-gateway|keycloak\"}"),

            Map.entry(
                    "monitoringExporters",
                    "up{job=~\"kafka-exporter|redis-exporter\"}"),

            Map.entry(
                    "outboxPendingMessages",
                    "app_outbox_pending_messages"),

            Map.entry(
                    "outboxOldestPendingAgeSeconds",
                    "app_outbox_oldest_pending_age_seconds"),

            Map.entry(
                    "transfersByStatus",
                    "app_transfers_count"),

            Map.entry(
                    "averageTransferDurationSeconds",
                    "app_transfers_duration_average_seconds"),

            Map.entry(
                    "reconciliationRunsByStatus",
                    "app_reconciliation_runs_count{status=~\"running|completed|failed\"}"),

            Map.entry(
                    "reconciliationRunsByType",
                    "app_reconciliation_runs_count{type=~\"scheduled|manual\"}"),

            Map.entry(
                    "reconciliationTransfersChecked",
                    "app_reconciliation_transfers_checked"),

            Map.entry(
                    "reconciliationDiscrepanciesFound",
                    "app_reconciliation_discrepancies_found"),

            Map.entry(
                    "reconciliationAnomaliesFound",
                    "app_reconciliation_anomalies_found"),

            Map.entry(
                    "kafkaConsumerGroupLag",
                    "kafka_consumergroup_lag_sum"),

            Map.entry(
                    "kafkaBrokers",
                    "kafka_brokers"),

            Map.entry(
                    "redisStatus",
                    "redis_up"),

            Map.entry(
                    "redisConnectedClients",
                    "redis_connected_clients"),

            Map.entry(
                    "redisMemoryUsedBytes",
                    "redis_memory_used_bytes")
    );

    private final PrometheusQueryClient prometheusQueryClient;

    public PlatformObservabilityService(
            PrometheusQueryClient prometheusQueryClient) {

        this.prometheusQueryClient = prometheusQueryClient;
    }

    public Mono<PlatformObservabilityResponse> getSnapshot() {

        return Flux.fromIterable(QUERIES.entrySet())

                .flatMap(
                        entry -> prometheusQueryClient
                                .query(entry.getValue())
                                .map(result -> Map.entry(
                                        entry.getKey(),
                                        result)),
                        QUERIES.size())

                .collectMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        LinkedHashMap::new)

                .map(this::buildResponse);
    }

    private PlatformObservabilityResponse buildResponse(
            Map<String, MetricQueryResult> metrics) {

        long availableQueries = metrics.values()
                .stream()
                .filter(MetricQueryResult::available)
                .count();

        SourceStatus sourceStatus;

        if (availableQueries == QUERIES.size()) {
            sourceStatus = SourceStatus.AVAILABLE;

        } else if (availableQueries == 0) {
            sourceStatus = SourceStatus.UNAVAILABLE;

        } else {
            sourceStatus = SourceStatus.DEGRADED;
        }

        return new PlatformObservabilityResponse(
                Instant.now(),
                sourceStatus,
                metrics);
    }
}

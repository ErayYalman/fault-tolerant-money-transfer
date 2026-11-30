package com.fintech.reconciliation.infrastructure.metrics;

import org.springframework.stereotype.Component;

import com.fintech.reconciliation.infrastructure.persistence.repository.ReconciliationRunRepository;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

@Component
public class ReconciliationMetrics implements MeterBinder {

    private final ReconciliationRunRepository repository;

    public ReconciliationMetrics(
            ReconciliationRunRepository repository) {
        this.repository = repository;
    }

    @Override
    public void bindTo(MeterRegistry registry) {

        registerRunCount(registry, "RUNNING", "status");
        registerRunCount(registry, "COMPLETED", "status");
        registerRunCount(registry, "FAILED", "status");

        registerRunCount(registry, "SCHEDULED", "type");
        registerRunCount(registry, "MANUAL", "type");

        registerAverageDuration(registry, "COMPLETED");
        registerAverageDuration(registry, "FAILED");

        Gauge.builder(
                "app.reconciliation.transfers.checked",
                repository,
                ReconciliationRunRepository::sumTransfersCheckedForCompletedRuns)
                .description(
                        "Total number of transfers checked by completed reconciliation runs.")
                .register(registry);

        Gauge.builder(
                "app.reconciliation.discrepancies.found",
                repository,
                ReconciliationRunRepository::sumDiscrepanciesForCompletedRuns)
                .description(
                        "Total number of discrepancies found by completed reconciliation runs.")
                .register(registry);

        Gauge.builder(
                "app.reconciliation.anomalies.found",
                repository,
                ReconciliationRunRepository::sumAnomaliesForCompletedRuns)
                .description(
                        "Total number of anomalies found by completed reconciliation runs.")
                .register(registry);
    }

    private void registerRunCount(
            MeterRegistry registry,
            String value,
            String tagName) {

        Gauge.builder(
                "app.reconciliation.runs.count",
                repository,
                repo -> "status".equals(tagName)
                        ? repo.countByStatus(value)
                        : repo.countByRunType(value))
                .description(
                        "Number of reconciliation runs grouped by status or type.")
                .tag(tagName, value.toLowerCase())
                .register(registry);
    }

    private void registerAverageDuration(
            MeterRegistry registry,
            String status) {

        Gauge.builder(
                "app.reconciliation.run.duration.average.seconds",
                repository,
                repo -> {
                    Double duration =
                            repo.findAverageDurationSecondsByStatus(status);

                    return duration == null
                            ? 0.0
                            : Math.max(0.0, duration);
                })
                .description(
                        "Average duration of terminal reconciliation runs.")
                .tag("status", status.toLowerCase())
                .register(registry);
    }
}

package com.fintech.transfer.infrastructure.metrics;

import java.util.Locale;

import org.springframework.stereotype.Component;

import com.fintech.transfer.domain.model.TransferStatus;
import com.fintech.transfer.infrastructure.persistence.repository.TransferJpaRepository;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

@Component
public class TransferMetrics implements MeterBinder {

    private final TransferJpaRepository repository;

    public TransferMetrics(TransferJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public void bindTo(MeterRegistry registry) {

        for (TransferStatus status : TransferStatus.values()) {
            Gauge.builder(
                    "app.transfers.count",
                    repository,
                    repo -> repo.countByStatus(status))
                    .description(
                            "Number of transfers grouped by lifecycle status.")
                    .tag(
                            "status",
                            status.name().toLowerCase(Locale.ROOT))
                    .register(registry);
        }

        registerAverageDurationGauge(
                registry,
                TransferStatus.COMPLETED);

        registerAverageDurationGauge(
                registry,
                TransferStatus.COMPENSATED);
    }

    private void registerAverageDurationGauge(
            MeterRegistry registry,
            TransferStatus status) {

        String outcome = status.name().toLowerCase(Locale.ROOT);

        Gauge.builder(
                "app.transfers.duration.average.seconds",
                repository,
                repo -> {
                    Double duration =
                            repo.findAverageDurationSecondsByStatus(
                                    status.name());

                    return duration == null
                            ? 0.0
                            : Math.max(0.0, duration);
                })
                .description(
                        "Average duration of terminal transfers in seconds.")
                .tag("outcome", outcome)
                .register(registry);
    }
}

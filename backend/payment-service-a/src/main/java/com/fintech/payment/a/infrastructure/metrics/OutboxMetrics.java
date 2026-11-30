package com.fintech.payment.a.infrastructure.metrics;

import java.time.Clock;
import java.time.Duration;

import org.springframework.stereotype.Component;

import com.fintech.payment.a.infrastructure.persistence.entity.OutboxStatus;
import com.fintech.payment.a.infrastructure.persistence.repository.OutboxJpaRepository;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

@Component
public class OutboxMetrics implements MeterBinder {

    private static final String SERVICE_NAME = "payment-service-a";

    private final OutboxJpaRepository repository;
    private final Clock clock;

    public OutboxMetrics(
            OutboxJpaRepository repository,
            Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public void bindTo(MeterRegistry registry) {

        Gauge.builder(
                "app.outbox.pending.messages",
                repository,
                repo -> repo.countByStatus(OutboxStatus.PENDING))
                .description("Number of pending Outbox messages.")
                .tag("service", SERVICE_NAME)
                .register(registry);

        Gauge.builder(
                "app.outbox.oldest.pending.age.seconds",
                repository,
                repo -> repo.findFirstByStatusOrderByCreatedAtAscIdAsc(
                                OutboxStatus.PENDING)
                        .map(message -> Math.max(
                                0.0,
                                Duration.between(
                                        message.getCreatedAt(),
                                        clock.instant())
                                        .toMillis() / 1000.0))
                        .orElse(0.0))
                .description("Age in seconds of the oldest pending Outbox message.")
                .tag("service", SERVICE_NAME)
                .register(registry);
    }
}

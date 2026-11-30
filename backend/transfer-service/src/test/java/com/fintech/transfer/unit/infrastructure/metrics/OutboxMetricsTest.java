package com.fintech.transfer.unit.infrastructure.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fintech.transfer.infrastructure.metrics.OutboxMetrics;
import com.fintech.transfer.infrastructure.persistence.entity.OutboxJpaEntity;
import com.fintech.transfer.infrastructure.persistence.entity.OutboxStatus;
import com.fintech.transfer.infrastructure.persistence.repository.OutboxJpaRepository;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class OutboxMetricsTest {

    private static final Instant NOW =
            Instant.parse("2026-11-30T12:00:00Z");

    @Mock
    private OutboxJpaRepository repository;

    private SimpleMeterRegistry registry;
    private Clock clock;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
    }

    @Test
    void shouldExposePendingCountAndOldestMessageAge() {
        OutboxJpaEntity oldestMessage = new OutboxJpaEntity();
        oldestMessage.setCreatedAt(NOW.minusSeconds(30));

        when(repository.countByStatus(OutboxStatus.PENDING))
                .thenReturn(3L);

        when(repository.findFirstByStatusOrderByCreatedAtAscIdAsc(
                OutboxStatus.PENDING))
                .thenReturn(Optional.of(oldestMessage));

        new OutboxMetrics(repository, clock).bindTo(registry);

        double pendingCount = registry
                .get("app.outbox.pending.messages")
                .tag("service", "transfer-service")
                .gauge()
                .value();

        double oldestAge = registry
                .get("app.outbox.oldest.pending.age.seconds")
                .tag("service", "transfer-service")
                .gauge()
                .value();

        assertThat(pendingCount).isEqualTo(3.0);
        assertThat(oldestAge).isEqualTo(30.0);
    }

    @Test
    void shouldExposeZeroWhenNoPendingMessagesExist() {
        when(repository.countByStatus(OutboxStatus.PENDING))
                .thenReturn(0L);

        when(repository.findFirstByStatusOrderByCreatedAtAscIdAsc(
                OutboxStatus.PENDING))
                .thenReturn(Optional.empty());

        new OutboxMetrics(repository, clock).bindTo(registry);

        assertThat(registry
                .get("app.outbox.pending.messages")
                .tag("service", "transfer-service")
                .gauge()
                .value())
                .isZero();

        assertThat(registry
                .get("app.outbox.oldest.pending.age.seconds")
                .tag("service", "transfer-service")
                .gauge()
                .value())
                .isZero();
    }
}

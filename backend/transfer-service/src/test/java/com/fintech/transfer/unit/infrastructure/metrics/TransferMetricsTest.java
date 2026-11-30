package com.fintech.transfer.unit.infrastructure.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fintech.transfer.domain.model.TransferStatus;
import com.fintech.transfer.infrastructure.metrics.TransferMetrics;
import com.fintech.transfer.infrastructure.persistence.repository.TransferJpaRepository;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class TransferMetricsTest {

    @Mock
    private TransferJpaRepository repository;

    private SimpleMeterRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
    }

    @Test
    void shouldExposeTransferCountsByStatus() {
        when(repository.countByStatus(any(TransferStatus.class)))
                .thenAnswer(invocation -> {
                    TransferStatus status = invocation.getArgument(0);

                    return switch (status) {
                        case COMPLETED -> 12L;
                        case COMPENSATED -> 3L;
                        case DEBIT_FAILED -> 2L;
                        case CREDIT_REQUESTED -> 1L;
                        default -> 0L;
                    };
                });

        when(repository.findAverageDurationSecondsByStatus("COMPLETED"))
                .thenReturn(2.5);

        when(repository.findAverageDurationSecondsByStatus("COMPENSATED"))
                .thenReturn(5.0);

        new TransferMetrics(repository).bindTo(registry);

        assertThat(registry
                .get("app.transfers.count")
                .tag("status", "completed")
                .gauge()
                .value())
                .isEqualTo(12.0);

        assertThat(registry
                .get("app.transfers.count")
                .tag("status", "compensated")
                .gauge()
                .value())
                .isEqualTo(3.0);

        assertThat(registry
                .get("app.transfers.count")
                .tag("status", "debit_failed")
                .gauge()
                .value())
                .isEqualTo(2.0);

        assertThat(registry
                .get("app.transfers.duration.average.seconds")
                .tag("outcome", "completed")
                .gauge()
                .value())
                .isEqualTo(2.5);

        assertThat(registry
                .get("app.transfers.duration.average.seconds")
                .tag("outcome", "compensated")
                .gauge()
                .value())
                .isEqualTo(5.0);
    }

    @Test
    void shouldExposeZeroDurationWhenNoTerminalTransfersExist() {
        when(repository.countByStatus(any(TransferStatus.class)))
                .thenReturn(0L);

        when(repository.findAverageDurationSecondsByStatus("COMPLETED"))
                .thenReturn(null);

        when(repository.findAverageDurationSecondsByStatus("COMPENSATED"))
                .thenReturn(null);

        new TransferMetrics(repository).bindTo(registry);

        assertThat(registry
                .get("app.transfers.count")
                .tag("status", "completed")
                .gauge()
                .value())
                .isZero();

        assertThat(registry
                .get("app.transfers.duration.average.seconds")
                .tag("outcome", "completed")
                .gauge()
                .value())
                .isZero();

        assertThat(registry
                .get("app.transfers.duration.average.seconds")
                .tag("outcome", "compensated")
                .gauge()
                .value())
                .isZero();
    }
}
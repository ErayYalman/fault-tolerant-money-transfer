package com.fintech.payment.b.infrastructure.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fintech.payment.b.support.PaymentBPostgresTestResource;

import io.micrometer.core.instrument.MeterRegistry;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
@QuarkusTestResource(PaymentBPostgresTestResource.class)
class OutboxMetricsTest {

    private static final String SERVICE_NAME = "payment-service-b";

    @Inject
    DataSource dataSource;

    @Inject
    MeterRegistry meterRegistry;

    @BeforeEach
    void cleanDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {

            statement.executeUpdate("DELETE FROM outbox_events");
        }
    }

    @Test
    void shouldExposePendingCountAndOldestMessageAge()
            throws Exception {

        Instant now = Instant.now();

        insertOutboxMessage(
                "PENDING",
                now.minusSeconds(60));

        insertOutboxMessage(
                "PENDING",
                now.minusSeconds(30));

        insertOutboxMessage(
                "PUBLISHED",
                now.minusSeconds(120));

        double pendingCount = getGaugeValue(
                "app.outbox.pending.messages");

        double oldestAge = getGaugeValue(
                "app.outbox.oldest.pending.age.seconds");

        assertEquals(2.0, pendingCount, 0.001);

        assertTrue(
                oldestAge >= 60.0 && oldestAge < 90.0,
                "Oldest pending message age should be approximately 60 seconds, "
                        + "but was " + oldestAge);
    }

    @Test
    void shouldExposeZeroWhenNoPendingMessagesExist() {

        assertEquals(
                0.0,
                getGaugeValue("app.outbox.pending.messages"),
                0.001);

        assertEquals(
                0.0,
                getGaugeValue("app.outbox.oldest.pending.age.seconds"),
                0.001);
    }

    private double getGaugeValue(String metricName) {
        return meterRegistry
                .get(metricName)
                .tag("service", SERVICE_NAME)
                .gauge()
                .value();
    }

    private void insertOutboxMessage(
            String status,
            Instant createdAt) throws Exception {

        String sql = """
                INSERT INTO outbox_events (
                    id,
                    aggregate_type,
                    aggregate_id,
                    event_type,
                    payload,
                    status,
                    created_at
                )
                VALUES (
                    ?,
                    'TRANSFER',
                    ?,
                    'test-event',
                    '{}'::jsonb,
                    ?,
                    ?
                )
                """;

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement(sql)) {

            statement.setObject(1, UUID.randomUUID());
            statement.setObject(2, UUID.randomUUID());
            statement.setString(3, status);
            statement.setTimestamp(
                    4,
                    Timestamp.from(createdAt));

            statement.executeUpdate();
        }
    }
}

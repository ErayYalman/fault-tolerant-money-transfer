package com.fintech.payment.b.infrastructure.metrics;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import javax.sql.DataSource;

import org.jboss.logging.Logger;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.quarkus.runtime.Startup;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;

@Startup
@ApplicationScoped
public class OutboxMetrics {

    private static final Logger LOG =
            Logger.getLogger(OutboxMetrics.class);

    private static final String SERVICE_NAME = "payment-service-b";

    private static final String PENDING_COUNT_SQL = """
            SELECT COUNT(*)
            FROM outbox_events
            WHERE status = 'PENDING'
            """;

    private static final String OLDEST_PENDING_SQL = """
            SELECT MIN(created_at)
            FROM outbox_events
            WHERE status = 'PENDING'
            """;

    private final DataSource dataSource;
    private final MeterRegistry meterRegistry;
    private final Clock clock;

    public OutboxMetrics(
            DataSource dataSource,
            MeterRegistry meterRegistry,
            Clock clock) {
        this.dataSource = dataSource;
        this.meterRegistry = meterRegistry;
        this.clock = clock;
    }

    @PostConstruct
    void registerMetrics() {

        Gauge.builder(
                "app.outbox.pending.messages",
                this,
                metrics -> metrics.readPendingMessageCount())
                .description("Number of pending Outbox messages.")
                .tag("service", SERVICE_NAME)
                .register(meterRegistry);

        Gauge.builder(
                "app.outbox.oldest.pending.age.seconds",
                this,
                metrics -> metrics.readOldestPendingMessageAge())
                .description(
                        "Age in seconds of the oldest pending Outbox message.")
                .tag("service", SERVICE_NAME)
                .register(meterRegistry);
    }

    double readPendingMessageCount() {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement(PENDING_COUNT_SQL);
                ResultSet resultSet = statement.executeQuery()) {

            if (!resultSet.next()) {
                return 0.0;
            }

            return resultSet.getLong(1);

        } catch (SQLException exception) {
            LOG.warn(
                    "Unable to read Bank B pending Outbox message count: "
                            + exception.getMessage());

            return Double.NaN;
        }
    }

    double readOldestPendingMessageAge() {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement(OLDEST_PENDING_SQL);
                ResultSet resultSet = statement.executeQuery()) {

            if (!resultSet.next()) {
                return 0.0;
            }

            Timestamp oldestCreatedAt = resultSet.getTimestamp(1);

            if (oldestCreatedAt == null) {
                return 0.0;
            }

            Instant createdAt = oldestCreatedAt.toInstant();

            return Math.max(
                    0.0,
                    Duration.between(createdAt, clock.instant())
                            .toMillis() / 1000.0);

        } catch (SQLException exception) {
            LOG.warn(
                    "Unable to read Bank B oldest pending Outbox age: "
                            + exception.getMessage());

            return Double.NaN;
        }
    }
}

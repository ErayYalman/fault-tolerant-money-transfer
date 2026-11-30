package com.fintech.reconciliation.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import io.micrometer.core.instrument.MeterRegistry;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ReconciliationMetricsIntegrationTest {

    private static final Instant BASE_TIME =
            Instant.parse("2026-11-30T10:00:00Z");

    @SuppressWarnings("resource")
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("reconciliation_metrics_test_db")
                    .withUsername("reconciliation_metrics_test_user")
                    .withPassword("reconciliation_metrics_test_password");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MeterRegistry meterRegistry;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM anomaly_scores");
        jdbcTemplate.update("DELETE FROM reconciliation_discrepancies");
        jdbcTemplate.update("DELETE FROM reconciliation_runs");
    }

    @Test
    void shouldExposeRunCountsAndBusinessTotals() {

        insertRun(
                "MANUAL",
                "COMPLETED",
                BASE_TIME,
                BASE_TIME.plusSeconds(5),
                10,
                2,
                1);

        insertRun(
                "SCHEDULED",
                "COMPLETED",
                BASE_TIME.plusSeconds(10),
                BASE_TIME.plusSeconds(25),
                20,
                4,
                2);

        insertRun(
                "MANUAL",
                "FAILED",
                BASE_TIME.plusSeconds(30),
                BASE_TIME.plusSeconds(37),
                0,
                0,
                0);

        insertRun(
                "SCHEDULED",
                "RUNNING",
                BASE_TIME.plusSeconds(40),
                null,
                0,
                0,
                0);

        assertThat(gauge(
                "app.reconciliation.runs.count",
                "status",
                "running"))
                .isEqualTo(1.0);

        assertThat(gauge(
                "app.reconciliation.runs.count",
                "status",
                "completed"))
                .isEqualTo(2.0);

        assertThat(gauge(
                "app.reconciliation.runs.count",
                "status",
                "failed"))
                .isEqualTo(1.0);

        assertThat(gauge(
                "app.reconciliation.runs.count",
                "type",
                "scheduled"))
                .isEqualTo(2.0);

        assertThat(gauge(
                "app.reconciliation.runs.count",
                "type",
                "manual"))
                .isEqualTo(2.0);

        assertThat(gauge("app.reconciliation.transfers.checked"))
                .isEqualTo(30.0);

        assertThat(gauge("app.reconciliation.discrepancies.found"))
                .isEqualTo(6.0);

        assertThat(gauge("app.reconciliation.anomalies.found"))
                .isEqualTo(3.0);

        assertThat(gauge(
                "app.reconciliation.run.duration.average.seconds",
                "status",
                "completed"))
                .isEqualTo(10.0);

        assertThat(gauge(
                "app.reconciliation.run.duration.average.seconds",
                "status",
                "failed"))
                .isEqualTo(7.0);
    }

    @Test
    void shouldExposeZeroWhenNoReconciliationRunsExist() {

        assertThat(gauge(
                "app.reconciliation.runs.count",
                "status",
                "completed"))
                .isZero();

        assertThat(gauge("app.reconciliation.transfers.checked"))
                .isZero();

        assertThat(gauge("app.reconciliation.discrepancies.found"))
                .isZero();

        assertThat(gauge("app.reconciliation.anomalies.found"))
                .isZero();

        assertThat(gauge(
                "app.reconciliation.run.duration.average.seconds",
                "status",
                "completed"))
                .isZero();
    }

    private double gauge(String name) {
        return meterRegistry
                .get(name)
                .gauge()
                .value();
    }

    private double gauge(
            String name,
            String tagName,
            String tagValue) {

        return meterRegistry
                .get(name)
                .tag(tagName, tagValue)
                .gauge()
                .value();
    }

    private void insertRun(
            String runType,
            String status,
            Instant startedAt,
            Instant finishedAt,
            int transfersChecked,
            int discrepanciesFound,
            int anomaliesFound) {

        jdbcTemplate.update(
                """
                INSERT INTO reconciliation_runs (
                    id,
                    business_date,
                    period_start,
                    period_end,
                    run_type,
                    status,
                    transfers_checked,
                    discrepancies_found,
                    anomalies_found,
                    anomaly_scoring_status,
                    anomaly_scoring_attempted_count,
                    anomaly_scoring_failed_count,
                    started_at,
                    finished_at,
                    created_at
                )
                VALUES (
                    ?, DATE '2026-11-29',
                    ?, ?, ?, ?, ?, ?, ?,
                    'NOT_REQUIRED', 0, 0, ?, ?, ?
                )
                """,
                UUID.randomUUID(),
                Timestamp.from(BASE_TIME),
                Timestamp.from(BASE_TIME.plusSeconds(86400)),
                runType,
                status,
                transfersChecked,
                discrepanciesFound,
                anomaliesFound,
                Timestamp.from(startedAt),
                finishedAt == null ? null : Timestamp.from(finishedAt),
                Timestamp.from(startedAt));
    }
}

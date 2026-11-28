package com.fintech.payment.a.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fintech.payment.a.application.exception.IdempotencyConflictException;
import com.fintech.payment.a.application.messaging.command.CreditRequestedCommand;

@Testcontainers
@SpringBootTest(properties = {
        "app.kafka.enabled=false",
        "app.outbox.relay.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CreditCommandHandlingIntegrationTest {

    @SuppressWarnings("resource")
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("payment_a_credit_test_db")
                    .withUsername("payment_a_credit_test_user")
                    .withPassword("payment_a_credit_test_password");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CreditCommandHandlingService creditHandlingService;

    @BeforeEach
    void cleanDatabase() {
        dropFailureTrigger();

        jdbcTemplate.update("DELETE FROM inbox_messages");
        jdbcTemplate.update("DELETE FROM ledger_entries");
        jdbcTemplate.update("DELETE FROM outbox_events");
        jdbcTemplate.update("DELETE FROM accounts");
    }

    @AfterEach
    void cleanupFailureTrigger() {
        dropFailureTrigger();
    }

    @Test
    void shouldCreditAccountAndPersistLedgerInboxAndOutbox() {

        UUID accountId = createAccount(
                new BigDecimal("75.00"),
                "ACTIVE");

        CreditRequestedCommand command = command(
                accountId,
                new BigDecimal("25.00"));

        assertThat(creditHandlingService.handle(command))
                .isEqualTo(CreditCommandHandlingService.Result.PROCESSED);

        assertThat(balance(accountId))
                .isEqualByComparingTo("100.00");

        assertThat(version(accountId))
                .isEqualTo(1L);

        assertThat(count("ledger_entries"))
                .isEqualTo(1L);

        assertThat(count("inbox_messages"))
                .isEqualTo(1L);

        assertThat(countOutbox("credit-completed", "PENDING"))
                .isEqualTo(1L);

        assertThat(ledgerBalance("balance_before"))
                .isEqualByComparingTo("75.00");

        assertThat(ledgerBalance("balance_after"))
                .isEqualByComparingTo("100.00");

        assertThat(outboxLedgerEntryId())
                .isEqualTo(ledgerEntryId());

        assertThat(outboxCorrelationId())
                .isEqualTo(command.correlationId().toString());
    }

    @Test
    void shouldNotCreditAccountTwiceForDuplicateLogicalOperation() {

        UUID accountId = createAccount(
                new BigDecimal("75.00"),
                "ACTIVE");

        CreditRequestedCommand first = command(
                accountId,
                new BigDecimal("25.00"));

        CreditRequestedCommand duplicate = new CreditRequestedCommand(
                UUID.randomUUID(),
                first.correlationId(),
                first.transferId(),
                "credit-retry-" + UUID.randomUUID(),
                first.accountId(),
                first.amount(),
                first.currency());

        assertThat(creditHandlingService.handle(first))
                .isEqualTo(CreditCommandHandlingService.Result.PROCESSED);

        assertThat(creditHandlingService.handle(duplicate))
                .isEqualTo(CreditCommandHandlingService.Result.DUPLICATE);

        assertThat(balance(accountId))
                .isEqualByComparingTo("100.00");

        assertThat(count("ledger_entries"))
                .isEqualTo(1L);

        assertThat(count("inbox_messages"))
                .isEqualTo(1L);

        assertThat(countOutbox("credit-completed", "PENDING"))
                .isEqualTo(1L);
    }

    @Test
    void shouldRejectSameLogicalOperationWithDifferentAmount() {

        UUID accountId = createAccount(
                new BigDecimal("75.00"),
                "ACTIVE");

        CreditRequestedCommand first = command(
                accountId,
                new BigDecimal("25.00"));

        CreditRequestedCommand conflicting = new CreditRequestedCommand(
                UUID.randomUUID(),
                first.correlationId(),
                first.transferId(),
                "credit-conflict-" + UUID.randomUUID(),
                first.accountId(),
                new BigDecimal("30.00"),
                first.currency());

        assertThat(creditHandlingService.handle(first))
                .isEqualTo(CreditCommandHandlingService.Result.PROCESSED);

        assertThatThrownBy(
                () -> creditHandlingService.handle(conflicting))
                .isInstanceOf(IdempotencyConflictException.class);

        assertThat(balance(accountId))
                .isEqualByComparingTo("100.00");

        assertThat(count("ledger_entries"))
                .isEqualTo(1L);

        assertThat(count("inbox_messages"))
                .isEqualTo(1L);

        assertThat(countOutbox("credit-completed", "PENDING"))
                .isEqualTo(1L);
    }

    @Test
    void shouldPublishFailureWhenAccountIsFrozen() {

        UUID accountId = createAccount(
                new BigDecimal("75.00"),
                "FROZEN");

        CreditRequestedCommand command = command(
                accountId,
                new BigDecimal("25.00"));

        assertThat(creditHandlingService.handle(command))
                .isEqualTo(CreditCommandHandlingService.Result.BUSINESS_FAILURE);

        assertThat(balance(accountId))
                .isEqualByComparingTo("75.00");

        assertThat(version(accountId))
                .isEqualTo(0L);

        assertThat(count("ledger_entries"))
                .isZero();

        assertThat(count("inbox_messages"))
                .isEqualTo(1L);

        assertThat(countOutbox("credit-failed", "PENDING"))
                .isEqualTo(1L);

        assertThat(failureReason())
                .isEqualTo("ACCOUNT_NOT_ACTIVE");
    }

    @Test
    void shouldPublishFailureWhenAccountDoesNotExist() {

        CreditRequestedCommand command = command(
                UUID.randomUUID(),
                new BigDecimal("25.00"));

        assertThat(creditHandlingService.handle(command))
                .isEqualTo(CreditCommandHandlingService.Result.BUSINESS_FAILURE);

        assertThat(count("ledger_entries"))
                .isZero();

        assertThat(count("inbox_messages"))
                .isEqualTo(1L);

        assertThat(countOutbox("credit-failed", "PENDING"))
                .isEqualTo(1L);

        assertThat(failureReason())
                .isEqualTo("ACCOUNT_NOT_FOUND");
    }

    @Test
    void shouldRollbackCreditWhenOutboxInsertFails() {

        UUID accountId = createAccount(
                new BigDecimal("75.00"),
                "ACTIVE");

        CreditRequestedCommand command = command(
                accountId,
                new BigDecimal("25.00"));

        installFailureTrigger();

        try {
            assertThatThrownBy(
                    () -> creditHandlingService.handle(command))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            dropFailureTrigger();
        }

        // Account update, ledger, Inbox ve Outbox birlikte rollback olmalı.
        assertThat(balance(accountId))
                .isEqualByComparingTo("75.00");

        assertThat(version(accountId))
                .isEqualTo(0L);

        assertThat(count("ledger_entries"))
                .isZero();

        assertThat(count("inbox_messages"))
                .isZero();

        assertThat(countOutbox("credit-completed", "PENDING"))
                .isZero();
    }

    private CreditRequestedCommand command(
            UUID accountId,
            BigDecimal amount) {
        return new CreditRequestedCommand(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "credit-" + UUID.randomUUID(),
                accountId,
                amount,
                "TRY"
        );
    }

    private UUID createAccount(
            BigDecimal initialBalance,
            String status) {

        UUID accountId = UUID.randomUUID();

        jdbcTemplate.update(
                """
                INSERT INTO accounts (
                    id,
                    account_number,
                    owner_subject,
                    balance,
                    currency,
                    status,
                    version,
                    updated_at
                )
                VALUES (?, ?, ?, ?, 'TRY', ?, 0, NOW())
                """,
                accountId,
                "CREDIT-TEST-" + UUID.randomUUID(),
                "credit-test-owner",
                initialBalance,
                status
        );

        return accountId;
    }

    private BigDecimal balance(UUID accountId) {
        return jdbcTemplate.queryForObject(
                "SELECT balance FROM accounts WHERE id = ?",
                BigDecimal.class,
                accountId);
    }

    private long version(UUID accountId) {
        return jdbcTemplate.queryForObject(
                "SELECT version FROM accounts WHERE id = ?",
                Long.class,
                accountId);
    }

    private long count(String table) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table,
                Long.class);
    }

    private long countOutbox(String eventType, String status) {
        return jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM outbox_events
                WHERE event_type = ?
                  AND status = ?
                """,
                Long.class,
                eventType,
                status);
    }

    private BigDecimal ledgerBalance(String columnName) {
        if (!"balance_before".equals(columnName)
                && !"balance_after".equals(columnName)) {
            throw new IllegalArgumentException(
                    "Unsupported ledger balance column");
        }

        return jdbcTemplate.queryForObject(
                "SELECT " + columnName + " FROM ledger_entries",
                BigDecimal.class);
    }

    private String ledgerEntryId() {
        return jdbcTemplate.queryForObject(
                "SELECT id::text FROM ledger_entries",
                String.class);
    }

    private String outboxLedgerEntryId() {
        return jdbcTemplate.queryForObject(
                """
                SELECT payload ->> 'ledgerEntryId'
                FROM outbox_events
                WHERE event_type = 'credit-completed'
                """,
                String.class);
    }

    private String outboxCorrelationId() {
        return jdbcTemplate.queryForObject(
                """
                SELECT payload ->> 'correlationId'
                FROM outbox_events
                WHERE event_type = 'credit-completed'
                """,
                String.class);
    }

    private String failureReason() {
        return jdbcTemplate.queryForObject(
                """
                SELECT payload ->> 'failureReason'
                FROM outbox_events
                WHERE event_type = 'credit-failed'
                """,
                String.class);
    }

    private void installFailureTrigger() {
        jdbcTemplate.execute("""
                CREATE OR REPLACE FUNCTION reject_credit_completed_outbox()
                RETURNS TRIGGER AS $$
                BEGIN
                    IF NEW.event_type = 'credit-completed' THEN
                        RAISE EXCEPTION 'Forced credit Outbox failure';
                    END IF;
                    RETURN NEW;
                END;
                $$ LANGUAGE plpgsql
                """);

        jdbcTemplate.execute("""
                CREATE TRIGGER trg_reject_credit_completed_outbox
                BEFORE INSERT ON outbox_events
                FOR EACH ROW
                EXECUTE FUNCTION reject_credit_completed_outbox()
                """);
    }

    private void dropFailureTrigger() {
        jdbcTemplate.execute("""
                DROP TRIGGER IF EXISTS trg_reject_credit_completed_outbox
                ON outbox_events
                """);

        jdbcTemplate.execute("""
                DROP FUNCTION IF EXISTS reject_credit_completed_outbox()
                """);
    }
}

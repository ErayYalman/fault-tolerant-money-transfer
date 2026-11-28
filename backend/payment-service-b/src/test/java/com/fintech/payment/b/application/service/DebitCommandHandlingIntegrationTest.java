package com.fintech.payment.b.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fintech.payment.b.application.exception.IdempotencyConflictException;
import com.fintech.payment.b.application.messaging.command.DebitRequestedCommand;
import com.fintech.payment.b.support.PaymentBPostgresTestResource;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
@QuarkusTestResource(PaymentBPostgresTestResource.class)
class DebitCommandHandlingIntegrationTest {

    private static final Instant INITIAL_AT =
            Instant.parse("2026-10-20T09:00:00Z");

    private static final String OWNER_SUBJECT = "bank-b-debit-owner";

    @Inject
    DebitCommandHandlingService debitHandlingService;

    @Inject
    DataSource dataSource;

    @BeforeEach
    void cleanDatabase() throws SQLException {
        dropFailureTrigger();

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {

            statement.executeUpdate("DELETE FROM outbox_events");
            statement.executeUpdate("DELETE FROM inbox_messages");
            statement.executeUpdate("DELETE FROM ledger_entries");
            statement.executeUpdate("DELETE FROM account_openings");
            statement.executeUpdate("DELETE FROM accounts");
        }
    }

    @AfterEach
    void cleanupFailureTrigger() throws SQLException {
        dropFailureTrigger();
    }

    @Test
    void shouldDebitAccountAndPersistLedgerInboxAndOutbox()
            throws SQLException {

        UUID accountId = createAccount(
                new BigDecimal("100.00"),
                "ACTIVE",
                OWNER_SUBJECT);

        DebitRequestedCommand command = command(
                accountId,
                new BigDecimal("25.00"),
                OWNER_SUBJECT);

        assertEquals(
                DebitCommandHandlingService.Result.PROCESSED,
                debitHandlingService.handle(command));

        assertMoney("75.00", readBalance(accountId));
        assertEquals(1L, readVersion(accountId));

        assertEquals(1L, count("SELECT COUNT(*) FROM ledger_entries"));
        assertEquals(1L, count("SELECT COUNT(*) FROM inbox_messages"));

        assertEquals(
                1L,
                countOutbox("debit-completed", "PENDING"));

        assertMoney("100.00", ledgerAmount("balance_before"));
        assertMoney("75.00", ledgerAmount("balance_after"));

        assertEquals(
                ledgerEntryId(),
                readOutboxLedgerEntryId());

        assertEquals(
                command.correlationId().toString(),
                readOutboxCorrelationId());
    }

    @Test
    void shouldNotDebitAccountTwiceForDuplicateLogicalOperation()
            throws SQLException {

        UUID accountId = createAccount(
                new BigDecimal("100.00"),
                "ACTIVE",
                OWNER_SUBJECT);

        DebitRequestedCommand first = command(
                accountId,
                new BigDecimal("25.00"),
                OWNER_SUBJECT);

        DebitRequestedCommand duplicate = new DebitRequestedCommand(
                UUID.randomUUID(),
                first.correlationId(),
                first.transferId(),
                first.ownerSubject(),
                "debit-retry-" + UUID.randomUUID(),
                first.accountId(),
                first.amount(),
                first.currency());

        assertEquals(
                DebitCommandHandlingService.Result.PROCESSED,
                debitHandlingService.handle(first));

        assertEquals(
                DebitCommandHandlingService.Result.DUPLICATE,
                debitHandlingService.handle(duplicate));

        assertMoney("75.00", readBalance(accountId));
        assertEquals(1L, count("SELECT COUNT(*) FROM ledger_entries"));
        assertEquals(1L, count("SELECT COUNT(*) FROM inbox_messages"));

        assertEquals(
                1L,
                countOutbox("debit-completed", "PENDING"));
    }

    @Test
    void shouldRejectSameLogicalOperationWithDifferentAmount()
            throws SQLException {

        UUID accountId = createAccount(
                new BigDecimal("100.00"),
                "ACTIVE",
                OWNER_SUBJECT);

        DebitRequestedCommand first = command(
                accountId,
                new BigDecimal("25.00"),
                OWNER_SUBJECT);

        DebitRequestedCommand conflicting = new DebitRequestedCommand(
                UUID.randomUUID(),
                first.correlationId(),
                first.transferId(),
                first.ownerSubject(),
                "debit-conflict-" + UUID.randomUUID(),
                first.accountId(),
                new BigDecimal("30.00"),
                first.currency());

        assertEquals(
                DebitCommandHandlingService.Result.PROCESSED,
                debitHandlingService.handle(first));

        assertThrows(
                IdempotencyConflictException.class,
                () -> debitHandlingService.handle(conflicting));

        assertMoney("75.00", readBalance(accountId));
        assertEquals(1L, count("SELECT COUNT(*) FROM ledger_entries"));
        assertEquals(1L, count("SELECT COUNT(*) FROM inbox_messages"));
    }

    @Test
    void shouldPublishFailureWhenAccountHasInsufficientFunds()
            throws SQLException {

        UUID accountId = createAccount(
                new BigDecimal("10.00"),
                "ACTIVE",
                OWNER_SUBJECT);

        DebitRequestedCommand command = command(
                accountId,
                new BigDecimal("25.00"),
                OWNER_SUBJECT);

        assertEquals(
                DebitCommandHandlingService.Result.BUSINESS_FAILURE,
                debitHandlingService.handle(command));

        assertMoney("10.00", readBalance(accountId));
        assertEquals(0L, readVersion(accountId));
        assertEquals(0L, count("SELECT COUNT(*) FROM ledger_entries"));
        assertEquals(1L, count("SELECT COUNT(*) FROM inbox_messages"));

        assertEquals(
                1L,
                countOutbox("debit-failed", "PENDING"));

        assertEquals(
                "INSUFFICIENT_FUNDS",
                readFailureReason());
    }

    @Test
    void shouldPublishFailureWhenAccountIsFrozen()
            throws SQLException {

        UUID accountId = createAccount(
                new BigDecimal("100.00"),
                "FROZEN",
                OWNER_SUBJECT);

        DebitRequestedCommand command = command(
                accountId,
                new BigDecimal("25.00"),
                OWNER_SUBJECT);

        assertEquals(
                DebitCommandHandlingService.Result.BUSINESS_FAILURE,
                debitHandlingService.handle(command));

        assertMoney("100.00", readBalance(accountId));
        assertEquals(0L, readVersion(accountId));
        assertEquals(0L, count("SELECT COUNT(*) FROM ledger_entries"));

        assertEquals(
                1L,
                countOutbox("debit-failed", "PENDING"));

        assertEquals(
                "ACCOUNT_NOT_ACTIVE",
                readFailureReason());
    }

    @Test
    void shouldRejectDebitWhenAccountBelongsToAnotherUser()
            throws SQLException {

        UUID accountId = createAccount(
                new BigDecimal("100.00"),
                "ACTIVE",
                "actual-account-owner");

        DebitRequestedCommand command = command(
                accountId,
                new BigDecimal("25.00"),
                "different-user");

        assertEquals(
                DebitCommandHandlingService.Result.BUSINESS_FAILURE,
                debitHandlingService.handle(command));

        assertMoney("100.00", readBalance(accountId));
        assertEquals(0L, count("SELECT COUNT(*) FROM ledger_entries"));

        assertEquals(
                "ACCOUNT_OWNERSHIP_MISMATCH",
                readFailureReason());
    }

    @Test
    void shouldRejectDebitWhenOwnerSubjectIsMissing()
            throws SQLException {

        UUID accountId = createAccount(
                new BigDecimal("100.00"),
                "ACTIVE",
                OWNER_SUBJECT);

        DebitRequestedCommand command = command(
                accountId,
                new BigDecimal("25.00"),
                null);

        assertEquals(
                DebitCommandHandlingService.Result.BUSINESS_FAILURE,
                debitHandlingService.handle(command));

        assertMoney("100.00", readBalance(accountId));

        assertEquals(
                "OWNER_SUBJECT_MISSING",
                readFailureReason());
    }

    @Test
    void shouldPublishFailureWhenAccountDoesNotExist()
            throws SQLException {

        DebitRequestedCommand command = command(
                UUID.randomUUID(),
                new BigDecimal("25.00"),
                OWNER_SUBJECT);

        assertEquals(
                DebitCommandHandlingService.Result.BUSINESS_FAILURE,
                debitHandlingService.handle(command));

        assertEquals(1L, count("SELECT COUNT(*) FROM inbox_messages"));

        assertEquals(
                1L,
                countOutbox("debit-failed", "PENDING"));

        assertEquals(
                "ACCOUNT_NOT_FOUND",
                readFailureReason());
    }

    @Test
    void shouldRollbackDebitWhenOutboxInsertFails()
            throws SQLException {

        UUID accountId = createAccount(
                new BigDecimal("100.00"),
                "ACTIVE",
                OWNER_SUBJECT);

        DebitRequestedCommand command = command(
                accountId,
                new BigDecimal("25.00"),
                OWNER_SUBJECT);

        installFailureTrigger();

        assertThrows(
                RuntimeException.class,
                () -> debitHandlingService.handle(command));

        assertMoney("100.00", readBalance(accountId));
        assertEquals(0L, readVersion(accountId));
        assertEquals(0L, count("SELECT COUNT(*) FROM ledger_entries"));
        assertEquals(0L, count("SELECT COUNT(*) FROM inbox_messages"));

        assertEquals(
                0L,
                countOutbox("debit-completed", "PENDING"));
    }

    private DebitRequestedCommand command(
            UUID accountId,
            BigDecimal amount,
            String ownerSubject) {

        return new DebitRequestedCommand(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                ownerSubject,
                "debit-" + UUID.randomUUID(),
                accountId,
                amount,
                "TRY");
    }

    private UUID createAccount(
            BigDecimal balance,
            String status,
            String ownerSubject) throws SQLException {

        UUID accountId = UUID.randomUUID();

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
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
                        VALUES (?, ?, ?, ?, 'TRY', ?, 0, ?)
                        """)) {

            statement.setObject(1, accountId);
            statement.setString(2, "DEBIT-" + accountId);
            statement.setString(3, ownerSubject);
            statement.setBigDecimal(4, balance);
            statement.setString(5, status);
            statement.setTimestamp(6, Timestamp.from(INITIAL_AT));

            statement.executeUpdate();
        }

        return accountId;
    }

    private BigDecimal readBalance(UUID accountId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT balance FROM accounts WHERE id = ?")) {

            statement.setObject(1, accountId);

            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    throw new AssertionError("Account not found");
                }

                return rs.getBigDecimal(1);
            }
        }
    }

    private long readVersion(UUID accountId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT version FROM accounts WHERE id = ?")) {

            statement.setObject(1, accountId);

            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    throw new AssertionError("Account not found");
                }

                return rs.getLong(1);
            }
        }
    }

    private long count(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rs = statement.executeQuery(sql)) {

            rs.next();
            return rs.getLong(1);
        }
    }

    private long countOutbox(String eventType, String status)
            throws SQLException {

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        """
                        SELECT COUNT(*)
                        FROM outbox_events
                        WHERE event_type = ?
                          AND status = ?
                        """)) {

            statement.setString(1, eventType);
            statement.setString(2, status);

            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private BigDecimal ledgerAmount(String columnName) throws SQLException {
        if (!"balance_before".equals(columnName)
                && !"balance_after".equals(columnName)) {
            throw new IllegalArgumentException(
                    "Unsupported ledger column");
        }

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rs = statement.executeQuery(
                        "SELECT " + columnName + " FROM ledger_entries")) {

            if (!rs.next()) {
                throw new AssertionError("Ledger entry not found");
            }

            return rs.getBigDecimal(1);
        }
    }

    private String ledgerEntryId() throws SQLException {
        return queryString(
                "SELECT id::text FROM ledger_entries");
    }

    private String readOutboxLedgerEntryId() throws SQLException {
        return queryString(
                """
                SELECT payload ->> 'ledgerEntryId'
                FROM outbox_events
                WHERE event_type = 'debit-completed'
                """);
    }

    private String readOutboxCorrelationId() throws SQLException {
        return queryString(
                """
                SELECT payload ->> 'correlationId'
                FROM outbox_events
                WHERE event_type = 'debit-completed'
                """);
    }

    private String readFailureReason() throws SQLException {
        return queryString(
                """
                SELECT payload ->> 'failureReason'
                FROM outbox_events
                WHERE event_type = 'debit-failed'
                """);
    }

    private String queryString(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rs = statement.executeQuery(sql)) {

            if (!rs.next()) {
                throw new AssertionError("Expected query result not found");
            }

            return rs.getString(1);
        }
    }

    private void installFailureTrigger() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {

            statement.execute("""
                    CREATE OR REPLACE FUNCTION reject_debit_completed_outbox()
                    RETURNS TRIGGER AS $$
                    BEGIN
                        IF NEW.event_type = 'debit-completed' THEN
                            RAISE EXCEPTION 'Forced debit Outbox failure';
                        END IF;
                        RETURN NEW;
                    END;
                    $$ LANGUAGE plpgsql
                    """);

            statement.execute("""
                    CREATE TRIGGER trg_reject_debit_completed_outbox
                    BEFORE INSERT ON outbox_events
                    FOR EACH ROW
                    EXECUTE FUNCTION reject_debit_completed_outbox()
                    """);
        }
    }

    private void dropFailureTrigger() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {

            statement.execute("""
                    DROP TRIGGER IF EXISTS trg_reject_debit_completed_outbox
                    ON outbox_events
                    """);

            statement.execute("""
                    DROP FUNCTION IF EXISTS reject_debit_completed_outbox()
                    """);
        }
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but received " + actual);
    }
}

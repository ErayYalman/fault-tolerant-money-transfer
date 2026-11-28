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

import com.fintech.payment.b.application.exception.CompensationInvariantViolationException;
import com.fintech.payment.b.application.messaging.command.DebitCompensationCommand;
import com.fintech.payment.b.application.messaging.command.DebitRequestedCommand;
import com.fintech.payment.b.support.PaymentBPostgresTestResource;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
@QuarkusTestResource(PaymentBPostgresTestResource.class)
class DebitCompensationHandlingIntegrationTest {

    private static final Instant INITIAL_AT =
            Instant.parse("2026-10-20T09:00:00Z");

    private static final String OWNER_SUBJECT =
            "payment-b-compensation-test-user";

    @Inject
    DebitCommandHandlingService debitHandlingService;

    @Inject
    DebitCompensationHandlingService compensationHandlingService;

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
    void shouldCompensateSuccessfulDebitAndPersistReversalAndEvent()
            throws SQLException {

        TransferContext context = createSuccessfulDebit(
                new BigDecimal("100.00"),
                new BigDecimal("25.00"));

        assertMoney("75.00", readBalance(context.accountId()));

        DebitCompensationCommand command = compensationCommand(context);

        assertEquals(
                DebitCompensationHandlingService.Result.PROCESSED,
                compensationHandlingService.handle(command));

        assertMoney("100.00", readBalance(context.accountId()));

        assertEquals(1L, countLedgerByType("DEBIT"));
        assertEquals(1L, countLedgerByType("REVERSAL"));
        assertEquals(2L, countInbox());

        assertEquals(
                1L,
                countOutbox("debit-completed", "PENDING"));

        assertEquals(
                1L,
                countOutbox("debit-compensated", "PENDING"));

        assertEquals(
                readLedgerEntryId("REVERSAL"),
                readOutboxReversalLedgerEntryId());
    }

    @Test
    void shouldNotCompensateTwiceForDuplicateLogicalOperation()
            throws SQLException {

        TransferContext context = createSuccessfulDebit(
                new BigDecimal("100.00"),
                new BigDecimal("25.00"));

        DebitCompensationCommand first =
                compensationCommand(context);

        DebitCompensationCommand duplicate =
                new DebitCompensationCommand(
                        UUID.randomUUID(),
                        first.correlationId(),
                        first.transferId(),
                        "compensation-retry-" + UUID.randomUUID(),
                        first.accountId(),
                        first.amount(),
                        first.currency(),
                        first.reason()
                );

        assertEquals(
                DebitCompensationHandlingService.Result.PROCESSED,
                compensationHandlingService.handle(first));

        assertEquals(
                DebitCompensationHandlingService.Result.DUPLICATE,
                compensationHandlingService.handle(duplicate));

        assertMoney("100.00", readBalance(context.accountId()));

        assertEquals(1L, countLedgerByType("DEBIT"));
        assertEquals(1L, countLedgerByType("REVERSAL"));
        assertEquals(2L, countInbox());

        assertEquals(
                1L,
                countOutbox("debit-compensated", "PENDING"));
    }

    @Test
    void shouldRejectCompensationWhenAmountDoesNotMatchOriginalDebit()
            throws SQLException {

        TransferContext context = createSuccessfulDebit(
                new BigDecimal("100.00"),
                new BigDecimal("25.00"));

        DebitCompensationCommand conflicting =
                compensationCommand(
                        context,
                        new BigDecimal("30.00"));

        assertThrows(
                CompensationInvariantViolationException.class,
                () -> compensationHandlingService.handle(conflicting));

        // Başarılı debit değişmemeli, REVERSAL oluşmamalı.
        assertMoney("75.00", readBalance(context.accountId()));

        assertEquals(1L, countLedgerByType("DEBIT"));
        assertEquals(0L, countLedgerByType("REVERSAL"));

        // Compensation transaction'ı rollback olduğu için
        // yalnızca ilk debit'in Inbox kaydı kalmalı.
        assertEquals(1L, countInbox());

        assertEquals(
                1L,
                countOutbox("debit-completed", "PENDING"));

        assertEquals(
                0L,
                countOutbox("debit-compensated", "PENDING"));
    }

    @Test
    void shouldRollbackWhenOriginalDebitDoesNotExist()
            throws SQLException {

        DebitCompensationCommand command =
                new DebitCompensationCommand(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "missing-debit-" + UUID.randomUUID(),
                        UUID.randomUUID(),
                        new BigDecimal("25.00"),
                        "TRY",
                        "DESTINATION_CREDIT_FAILED"
                );

        assertThrows(
                CompensationInvariantViolationException.class,
                () -> compensationHandlingService.handle(command));

        assertEquals(0L, countLedgerByType("REVERSAL"));
        assertEquals(0L, countInbox());
        assertEquals(
                0L,
                countOutbox("debit-compensated", "PENDING"));
    }

    @Test
    void shouldRollbackCompensationWhenOutboxInsertFails()
            throws SQLException {

        TransferContext context = createSuccessfulDebit(
                new BigDecimal("100.00"),
                new BigDecimal("25.00"));

        installFailureTrigger();

        DebitCompensationCommand command =
                compensationCommand(context);

        assertThrows(
                RuntimeException.class,
                () -> compensationHandlingService.handle(command));

        // Compensation transaction'ı tamamen geri alınmalı.
        assertMoney("75.00", readBalance(context.accountId()));

        assertEquals(1L, countLedgerByType("DEBIT"));
        assertEquals(0L, countLedgerByType("REVERSAL"));

        // Yalnızca ilk debit'in Inbox ve Outbox kayıtları kalmalı.
        assertEquals(1L, countInbox());

        assertEquals(
                1L,
                countOutbox("debit-completed", "PENDING"));

        assertEquals(
                0L,
                countOutbox("debit-compensated", "PENDING"));
    }

    @Test
    void shouldCompensateDebitEvenWhenAccountIsFrozen()
            throws SQLException {

        TransferContext context = createSuccessfulDebit(
                new BigDecimal("100.00"),
                new BigDecimal("25.00"));

        setAccountFrozen(context.accountId());

        assertEquals(
                DebitCompensationHandlingService.Result.PROCESSED,
                compensationHandlingService.handle(
                        compensationCommand(context)));

        assertMoney("100.00", readBalance(context.accountId()));

        assertEquals(1L, countLedgerByType("DEBIT"));
        assertEquals(1L, countLedgerByType("REVERSAL"));

        assertEquals(
                1L,
                countOutbox("debit-compensated", "PENDING"));
    }

    private TransferContext createSuccessfulDebit(
            BigDecimal initialBalance,
            BigDecimal debitAmount
    ) throws SQLException {

        UUID accountId = createAccount(
                initialBalance,
                "ACTIVE",
                OWNER_SUBJECT);

        UUID transferId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();

        DebitRequestedCommand debitCommand =
                new DebitRequestedCommand(
                        UUID.randomUUID(),
                        correlationId,
                        transferId,
                        OWNER_SUBJECT,
                        "debit-" + UUID.randomUUID(),
                        accountId,
                        debitAmount,
                        "TRY"
                );

        assertEquals(
                DebitCommandHandlingService.Result.PROCESSED,
                debitHandlingService.handle(debitCommand));

        return new TransferContext(
                accountId,
                transferId,
                correlationId,
                debitAmount
        );
    }

    private DebitCompensationCommand compensationCommand(
            TransferContext context
    ) {
        return compensationCommand(context, context.amount());
    }

    private DebitCompensationCommand compensationCommand(
            TransferContext context,
            BigDecimal amount
    ) {
        return new DebitCompensationCommand(
                UUID.randomUUID(),
                context.correlationId(),
                context.transferId(),
                "compensation-" + UUID.randomUUID(),
                context.accountId(),
                amount,
                "TRY",
                "DESTINATION_CREDIT_FAILED"
        );
    }

    private UUID createAccount(
            BigDecimal balance,
            String status,
            String ownerSubject
    ) throws SQLException {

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
            statement.setString(2, "COMP-" + accountId);
            statement.setString(3, ownerSubject);
            statement.setBigDecimal(4, balance);
            statement.setString(5, status);
            statement.setTimestamp(6, Timestamp.from(INITIAL_AT));

            statement.executeUpdate();
        }

        return accountId;
    }

    private void setAccountFrozen(UUID accountId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "UPDATE accounts SET status = 'FROZEN' WHERE id = ?")) {

            statement.setObject(1, accountId);
            statement.executeUpdate();
        }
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

    private long countLedgerByType(String entryType) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        """
                        SELECT COUNT(*)
                        FROM ledger_entries
                        WHERE entry_type = ?
                        """)) {

            statement.setString(1, entryType);

            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private long countInbox() throws SQLException {
        return count("SELECT COUNT(*) FROM inbox_messages");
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

    private String readLedgerEntryId(String entryType)
            throws SQLException {

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        """
                        SELECT id::text
                        FROM ledger_entries
                        WHERE entry_type = ?
                        """)) {

            statement.setString(1, entryType);

            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    throw new AssertionError("Ledger entry not found");
                }

                return rs.getString(1);
            }
        }
    }

    private String readOutboxReversalLedgerEntryId()
            throws SQLException {

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rs = statement.executeQuery(
                        """
                        SELECT payload ->> 'reversalLedgerEntryId'
                        FROM outbox_events
                        WHERE event_type = 'debit-compensated'
                        """)) {

            if (!rs.next()) {
                throw new AssertionError(
                        "Compensation Outbox event not found");
            }

            return rs.getString(1);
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

    private void installFailureTrigger() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {

            statement.execute("""
                    CREATE OR REPLACE FUNCTION reject_debit_compensated_outbox()
                    RETURNS TRIGGER AS $$
                    BEGIN
                        IF NEW.event_type = 'debit-compensated' THEN
                            RAISE EXCEPTION 'Forced debit compensation Outbox failure';
                        END IF;
                        RETURN NEW;
                    END;
                    $$ LANGUAGE plpgsql
                    """);

            statement.execute("""
                    CREATE TRIGGER trg_reject_debit_compensated_outbox
                    BEFORE INSERT ON outbox_events
                    FOR EACH ROW
                    EXECUTE FUNCTION reject_debit_compensated_outbox()
                    """);
        }
    }

    private void dropFailureTrigger() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {

            statement.execute("""
                    DROP TRIGGER IF EXISTS trg_reject_debit_compensated_outbox
                    ON outbox_events
                    """);

            statement.execute("""
                    DROP FUNCTION IF EXISTS reject_debit_compensated_outbox()
                    """);
        }
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual),
                "Expected monetary amount: " + expected);
    }

    private record TransferContext(
            UUID accountId,
            UUID transferId,
            UUID correlationId,
            BigDecimal amount
    ) {
    }
}

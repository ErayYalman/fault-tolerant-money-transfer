package com.fintech.payment.b.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fintech.payment.b.application.exception.IdempotencyConflictException;
import com.fintech.payment.b.application.exception.InternalTransferAccountNotFoundException;
import com.fintech.payment.b.domain.exception.AccountNotActiveException;
import com.fintech.payment.b.domain.exception.InsufficientFundsException;
import com.fintech.payment.b.support.PaymentBPostgresTestResource;

import io.quarkus.arc.Arc;
import io.quarkus.arc.ManagedContext;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
@QuarkusTestResource(PaymentBPostgresTestResource.class)
class InternalTransferApplicationIntegrationTest {

        private static final String OWNER = "internal-transfer-owner";
        private static final String OTHER_OWNER = "another-customer";

        private static final Instant INITIAL_AT = Instant.parse("2026-11-28T10:00:00Z");

        @Inject
        InternalTransferApplicationService applicationService;

        @Inject
        DataSource dataSource;

        @BeforeEach
        void cleanDatabase() throws SQLException {
                dropFailureTrigger();

                try (Connection connection = dataSource.getConnection();
                                Statement statement = connection.createStatement()) {

                        statement.executeUpdate("DELETE FROM internal_transfers");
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
        void shouldTransferBetweenTwoOwnedAccountsAtomically()
                        throws SQLException {

                UUID sourceId = createAccount(
                                OWNER, "BANK-B-SOURCE-001",
                                new BigDecimal("1000.00"), "ACTIVE");

                UUID destinationId = createAccount(
                                OWNER, "BANK-B-DESTINATION-001",
                                new BigDecimal("200.00"), "ACTIVE");

                InternalTransferCommand command = command(
                                sourceId,
                                destinationId,
                                new BigDecimal("100.00"),
                                "transfer-success-001");

                InternalTransferResult result = applicationService.execute(OWNER, command);

                assertFalse(result.replayed());
                assertEquals(OWNER, result.transfer().ownerSubject());
                assertEquals(sourceId, result.transfer().fromAccountId());
                assertEquals(destinationId, result.transfer().toAccountId());

                assertMoney("900.00", readBalance(sourceId));
                assertMoney("300.00", readBalance(destinationId));

                assertEquals(1L, readVersion(sourceId));
                assertEquals(1L, readVersion(destinationId));

                assertEquals(1L, count("SELECT COUNT(*) FROM internal_transfers"));
                assertEquals(2L, count("SELECT COUNT(*) FROM ledger_entries"));

                assertEquals(
                                1L,
                                countByTransferAndType(
                                                result.transfer().id(),
                                                "DEBIT"));

                assertEquals(
                                1L,
                                countByTransferAndType(
                                                result.transfer().id(),
                                                "CREDIT"));
        }

        @Test
        void shouldReplaySameRequestWithoutApplyingTransferTwice()
                        throws SQLException {

                UUID sourceId = createAccount(
                                OWNER, "BANK-B-SOURCE-002",
                                new BigDecimal("1000.00"), "ACTIVE");

                UUID destinationId = createAccount(
                                OWNER, "BANK-B-DESTINATION-002",
                                new BigDecimal("200.00"), "ACTIVE");

                InternalTransferCommand command = command(
                                sourceId,
                                destinationId,
                                new BigDecimal("100.00"),
                                "transfer-replay-001");

                InternalTransferResult first = applicationService.execute(OWNER, command);

                InternalTransferResult second = applicationService.execute(OWNER, command);

                assertFalse(first.replayed());
                assertTrue(second.replayed());

                assertEquals(
                                first.transfer().id(),
                                second.transfer().id());

                assertEquals(
                                first.transfer().correlationId(),
                                second.transfer().correlationId());

                assertMoney("900.00", readBalance(sourceId));
                assertMoney("300.00", readBalance(destinationId));

                assertEquals(1L, count("SELECT COUNT(*) FROM internal_transfers"));
                assertEquals(2L, count("SELECT COUNT(*) FROM ledger_entries"));
        }

        @Test
        void shouldRejectSameIdempotencyKeyWithDifferentRequestContent()
                        throws SQLException {

                UUID sourceId = createAccount(
                                OWNER, "BANK-B-SOURCE-003",
                                new BigDecimal("1000.00"), "ACTIVE");

                UUID destinationId = createAccount(
                                OWNER, "BANK-B-DESTINATION-003",
                                new BigDecimal("200.00"), "ACTIVE");

                InternalTransferCommand firstCommand = command(
                                sourceId,
                                destinationId,
                                new BigDecimal("100.00"),
                                "transfer-conflict-001");

                applicationService.execute(OWNER, firstCommand);

                InternalTransferCommand conflictingCommand = command(
                                sourceId,
                                destinationId,
                                new BigDecimal("150.00"),
                                "transfer-conflict-001");

                assertThrows(
                                IdempotencyConflictException.class,
                                () -> applicationService.execute(
                                                OWNER,
                                                conflictingCommand));

                assertMoney("900.00", readBalance(sourceId));
                assertMoney("300.00", readBalance(destinationId));

                assertEquals(1L, count("SELECT COUNT(*) FROM internal_transfers"));
                assertEquals(2L, count("SELECT COUNT(*) FROM ledger_entries"));
        }

        @Test
        void shouldNotAllowTransferToAnotherCustomersAccount()
                        throws SQLException {

                UUID sourceId = createAccount(
                                OWNER, "BANK-B-SOURCE-004",
                                new BigDecimal("1000.00"), "ACTIVE");

                UUID foreignDestinationId = createAccount(
                                OTHER_OWNER, "BANK-B-FOREIGN-004",
                                new BigDecimal("200.00"), "ACTIVE");

                InternalTransferCommand command = command(
                                sourceId,
                                foreignDestinationId,
                                new BigDecimal("100.00"),
                                "transfer-foreign-001");

                assertThrows(
                                InternalTransferAccountNotFoundException.class,
                                () -> applicationService.execute(OWNER, command));

                assertMoney("1000.00", readBalance(sourceId));
                assertMoney("200.00", readBalance(foreignDestinationId));

                assertEquals(0L, count("SELECT COUNT(*) FROM internal_transfers"));
                assertEquals(0L, count("SELECT COUNT(*) FROM ledger_entries"));
        }

        @Test
        void shouldRollbackDebitWhenDestinationAccountIsFrozen()
                        throws SQLException {

                UUID sourceId = createAccount(
                                OWNER, "BANK-B-SOURCE-005",
                                new BigDecimal("1000.00"), "ACTIVE");

                UUID destinationId = createAccount(
                                OWNER, "BANK-B-FROZEN-005",
                                new BigDecimal("200.00"), "FROZEN");

                InternalTransferCommand command = command(
                                sourceId,
                                destinationId,
                                new BigDecimal("100.00"),
                                "transfer-frozen-001");

                assertThrows(
                                AccountNotActiveException.class,
                                () -> applicationService.execute(OWNER, command));

                assertMoney("1000.00", readBalance(sourceId));
                assertMoney("200.00", readBalance(destinationId));

                assertEquals(0L, readVersion(sourceId));
                assertEquals(0L, readVersion(destinationId));

                assertEquals(0L, count("SELECT COUNT(*) FROM internal_transfers"));
                assertEquals(0L, count("SELECT COUNT(*) FROM ledger_entries"));
        }

        @Test
        void shouldRejectTransferWhenSourceHasInsufficientFunds()
                        throws SQLException {

                UUID sourceId = createAccount(
                                OWNER, "BANK-B-SOURCE-006",
                                new BigDecimal("50.00"), "ACTIVE");

                UUID destinationId = createAccount(
                                OWNER, "BANK-B-DESTINATION-006",
                                new BigDecimal("200.00"), "ACTIVE");

                InternalTransferCommand command = command(
                                sourceId,
                                destinationId,
                                new BigDecimal("100.00"),
                                "transfer-insufficient-001");

                assertThrows(
                                InsufficientFundsException.class,
                                () -> applicationService.execute(OWNER, command));

                assertMoney("50.00", readBalance(sourceId));
                assertMoney("200.00", readBalance(destinationId));

                assertEquals(0L, count("SELECT COUNT(*) FROM internal_transfers"));
                assertEquals(0L, count("SELECT COUNT(*) FROM ledger_entries"));
        }

        @Test
        void shouldRollbackAllWritesWhenLedgerInsertFails()
                        throws SQLException {

                UUID sourceId = createAccount(
                                OWNER, "BANK-B-SOURCE-007",
                                new BigDecimal("1000.00"), "ACTIVE");

                UUID destinationId = createAccount(
                                OWNER, "BANK-B-DESTINATION-007",
                                new BigDecimal("200.00"), "ACTIVE");

                installFailureTrigger();

                InternalTransferCommand command = command(
                                sourceId,
                                destinationId,
                                new BigDecimal("100.00"),
                                "transfer-rollback-001");

                assertThrows(
                                RuntimeException.class,
                                () -> applicationService.execute(OWNER, command));

                assertMoney("1000.00", readBalance(sourceId));
                assertMoney("200.00", readBalance(destinationId));

                assertEquals(0L, readVersion(sourceId));
                assertEquals(0L, readVersion(destinationId));

                assertEquals(0L, count("SELECT COUNT(*) FROM internal_transfers"));
                assertEquals(0L, count("SELECT COUNT(*) FROM ledger_entries"));
        }

        @Test
        void shouldProcessConcurrentDuplicateRequestsOnlyOnce()
                        throws Exception {

                UUID sourceId = createAccount(
                                OWNER, "BANK-B-SOURCE-008",
                                new BigDecimal("1000.00"), "ACTIVE");

                UUID destinationId = createAccount(
                                OWNER, "BANK-B-DESTINATION-008",
                                new BigDecimal("200.00"), "ACTIVE");

                InternalTransferCommand command = command(
                                sourceId,
                                destinationId,
                                new BigDecimal("100.00"),
                                "transfer-concurrent-001");

                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch start = new CountDownLatch(1);

                ExecutorService executor = Executors.newFixedThreadPool(2);

                try {
                        Future<InternalTransferResult> first = executor.submit(
                                        concurrentCall(ready, start, command));

                        Future<InternalTransferResult> second = executor.submit(
                                        concurrentCall(ready, start, command));

                        assertTrue(ready.await(10, TimeUnit.SECONDS));
                        start.countDown();

                        InternalTransferResult firstResult = first.get(20, TimeUnit.SECONDS);

                        InternalTransferResult secondResult = second.get(20, TimeUnit.SECONDS);

                        assertEquals(
                                        firstResult.transfer().id(),
                                        secondResult.transfer().id());

                        assertTrue(
                                        firstResult.replayed() != secondResult.replayed(),
                                        "Exactly one request must be the original operation");

                } finally {
                        executor.shutdownNow();
                }

                assertMoney("900.00", readBalance(sourceId));
                assertMoney("300.00", readBalance(destinationId));

                assertEquals(1L, count("SELECT COUNT(*) FROM internal_transfers"));
                assertEquals(2L, count("SELECT COUNT(*) FROM ledger_entries"));
        }

        @Test
        void shouldRejectConcurrentSameKeyWithDifferentAccountPairs()
                        throws Exception {

                UUID sourceOne = createAccount(
                                OWNER, "BANK-B-SOURCE-009-A",
                                new BigDecimal("1000.00"), "ACTIVE");

                UUID destinationOne = createAccount(
                                OWNER, "BANK-B-DESTINATION-009-A",
                                new BigDecimal("200.00"), "ACTIVE");

                UUID sourceTwo = createAccount(
                                OWNER, "BANK-B-SOURCE-009-B",
                                new BigDecimal("1000.00"), "ACTIVE");

                UUID destinationTwo = createAccount(
                                OWNER, "BANK-B-DESTINATION-009-B",
                                new BigDecimal("200.00"), "ACTIVE");

                String idempotencyKey = "transfer-concurrent-conflict-001";

                InternalTransferCommand firstCommand = command(
                                sourceOne,
                                destinationOne,
                                new BigDecimal("100.00"),
                                idempotencyKey);

                InternalTransferCommand secondCommand = command(
                                sourceTwo,
                                destinationTwo,
                                new BigDecimal("100.00"),
                                idempotencyKey);

                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch start = new CountDownLatch(1);

                ExecutorService executor = Executors.newFixedThreadPool(2);

                Object firstResult;
                Object secondResult;

                try {
                        Future<Object> first = executor.submit(
                                        concurrentCallReturningOutcome(
                                                        ready,
                                                        start,
                                                        firstCommand));

                        Future<Object> second = executor.submit(
                                        concurrentCallReturningOutcome(
                                                        ready,
                                                        start,
                                                        secondCommand));

                        assertTrue(ready.await(10, TimeUnit.SECONDS));
                        start.countDown();

                        firstResult = first.get(20, TimeUnit.SECONDS);
                        secondResult = second.get(20, TimeUnit.SECONDS);

                } finally {
                        executor.shutdownNow();
                }

                int successfulResults = (firstResult instanceof InternalTransferResult ? 1 : 0)
                                + (secondResult instanceof InternalTransferResult ? 1 : 0);

                int conflictResults = (firstResult instanceof IdempotencyConflictException ? 1 : 0)
                                + (secondResult instanceof IdempotencyConflictException ? 1 : 0);

                assertEquals(1, successfulResults);
                assertEquals(1, conflictResults);

                assertEquals(1L, count("SELECT COUNT(*) FROM internal_transfers"));
                assertEquals(2L, count("SELECT COUNT(*) FROM ledger_entries"));
        }

        private Callable<InternalTransferResult> concurrentCall(
                        CountDownLatch ready,
                        CountDownLatch start,
                        InternalTransferCommand command) {
                return () -> {
                        ready.countDown();

                        if (!start.await(10, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("Concurrent test did not start");
                        }

                        ManagedContext requestContext = Arc.container().requestContext();
                        requestContext.activate();
                        try {
                                return applicationService.execute(OWNER, command);
                        } finally {
                                requestContext.terminate();
                        }
                };
        }

        private Callable<Object> concurrentCallReturningOutcome(
                        CountDownLatch ready,
                        CountDownLatch start,
                        InternalTransferCommand command) {
                return () -> {
                        ready.countDown();

                        if (!start.await(10, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("Concurrent test did not start");
                        }

                        ManagedContext requestContext = Arc.container().requestContext();
                        requestContext.activate();
                        try {
                                return applicationService.execute(OWNER, command);
                        } catch (RuntimeException exception) {
                                return exception;
                        } finally {
                                requestContext.terminate();
                        }
                };
        }

        private InternalTransferCommand command(
                        UUID sourceId,
                        UUID destinationId,
                        BigDecimal amount,
                        String idempotencyKey) {
                return new InternalTransferCommand(
                                amount,
                                "TRY",
                                sourceId,
                                destinationId,
                                idempotencyKey);
        }

        private UUID createAccount(
                        String owner,
                        String accountNumber,
                        BigDecimal balance,
                        String status) throws SQLException {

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
                        statement.setString(2, accountNumber);
                        statement.setString(3, owner);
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
                                        throw new AssertionError("Account not found: " + accountId);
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
                                        throw new AssertionError("Account not found: " + accountId);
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

        private long countByTransferAndType(
                        UUID transferId,
                        String entryType) throws SQLException {

                try (Connection connection = dataSource.getConnection();
                                PreparedStatement statement = connection.prepareStatement(
                                                """
                                                                SELECT COUNT(*)
                                                                FROM ledger_entries
                                                                WHERE transfer_id = ?
                                                                  AND entry_type = ?
                                                                """)) {

                        statement.setObject(1, transferId);
                        statement.setString(2, entryType);

                        try (ResultSet rs = statement.executeQuery()) {
                                rs.next();
                                return rs.getLong(1);
                        }
                }
        }

        private void installFailureTrigger() throws SQLException {
                try (Connection connection = dataSource.getConnection();
                                Statement statement = connection.createStatement()) {

                        statement.execute("""
                                        CREATE OR REPLACE FUNCTION reject_internal_transfer_ledger()
                                        RETURNS TRIGGER AS $$
                                        BEGIN
                                            RAISE EXCEPTION 'Forced internal transfer ledger failure';
                                        END;
                                        $$ LANGUAGE plpgsql
                                        """);

                        statement.execute("""
                                        CREATE TRIGGER trg_reject_internal_transfer_ledger
                                        BEFORE INSERT ON ledger_entries
                                        FOR EACH ROW
                                        EXECUTE FUNCTION reject_internal_transfer_ledger()
                                        """);
                }
        }

        private void dropFailureTrigger() throws SQLException {
                try (Connection connection = dataSource.getConnection();
                                Statement statement = connection.createStatement()) {

                        statement.execute("""
                                        DROP TRIGGER IF EXISTS trg_reject_internal_transfer_ledger
                                        ON ledger_entries
                                        """);

                        statement.execute("""
                                        DROP FUNCTION IF EXISTS reject_internal_transfer_ledger()
                                        """);
                }
        }

        private void assertMoney(String expected, BigDecimal actual) {
                assertEquals(
                                0,
                                new BigDecimal(expected).compareTo(actual),
                                "Expected monetary amount: " + expected);
        }
}

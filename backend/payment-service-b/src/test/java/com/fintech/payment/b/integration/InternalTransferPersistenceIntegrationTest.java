package com.fintech.payment.b.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fintech.payment.b.domain.model.Account;
import com.fintech.payment.b.domain.model.InternalTransfer;
import com.fintech.payment.b.domain.port.out.AccountRepository;
import com.fintech.payment.b.domain.port.out.InternalTransferRepository;
import com.fintech.payment.b.support.PaymentBPostgresTestResource;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

@QuarkusTest
@QuarkusTestResource(PaymentBPostgresTestResource.class)
class InternalTransferPersistenceIntegrationTest {

    private static final String OWNER_SUBJECT = "internal-transfer-owner";

    private static final UUID FIRST_ACCOUNT_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000001");

    private static final UUID SECOND_ACCOUNT_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000002");

    private static final Instant CREATED_AT =
            Instant.parse("2026-11-28T10:00:00Z");

    @Inject
    DataSource dataSource;

    @Inject
    AccountRepository accountRepository;

    @Inject
    InternalTransferRepository internalTransferRepository;

    @BeforeEach
    void cleanDatabase() throws SQLException {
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

    @Test
    @Transactional
    void shouldLockAccountsInAscendingDatabaseIdOrder() throws SQLException {
        insertAccount(FIRST_ACCOUNT_ID, "LOCK-001");
        insertAccount(SECOND_ACCOUNT_ID, "LOCK-002");

        List<Account> lockedAccounts =
                accountRepository.findAllByIdsForUpdate(
                        List.of(SECOND_ACCOUNT_ID, FIRST_ACCOUNT_ID));

        assertEquals(
                List.of(FIRST_ACCOUNT_ID, SECOND_ACCOUNT_ID),
                lockedAccounts.stream()
                        .map(Account::getId)
                        .toList());
    }

    @Test
    @Transactional
    void shouldPersistAndFindInternalTransferByOwnerAndIdempotencyKey()
            throws SQLException {

        insertAccount(FIRST_ACCOUNT_ID, "PERSIST-001");
        insertAccount(SECOND_ACCOUNT_ID, "PERSIST-002");

        InternalTransfer transfer = createTransfer(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "internal-transfer-persist-001",
                "a".repeat(64));

        internalTransferRepository.save(transfer);

        InternalTransfer persisted =
                internalTransferRepository
                        .findByOwnerSubjectAndIdempotencyKey(
                                OWNER_SUBJECT,
                                "internal-transfer-persist-001")
                        .orElseThrow();

        assertEquals(transfer, persisted);
    }

    @Test
    void shouldEnforceOwnerScopedIdempotencyKeyAtDatabaseLevel()
            throws SQLException {

        insertAccount(FIRST_ACCOUNT_ID, "IDEMPOTENCY-001");
        insertAccount(SECOND_ACCOUNT_ID, "IDEMPOTENCY-002");

        InternalTransfer first = createTransfer(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "same-idempotency-key",
                "b".repeat(64));

        InternalTransfer second = createTransfer(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "same-idempotency-key",
                "c".repeat(64));

        insertTransferDirect(first);

        SQLException exception = assertThrows(
                SQLException.class,
                () -> insertTransferDirect(second));

        assertEquals("23505", exception.getSQLState());
    }

    private InternalTransfer createTransfer(
            UUID transferId,
            UUID correlationId,
            String idempotencyKey,
            String fingerprint) {

        return new InternalTransfer(
                transferId,
                correlationId,
                OWNER_SUBJECT,
                FIRST_ACCOUNT_ID,
                SECOND_ACCOUNT_ID,
                new BigDecimal("25.00"),
                "TRY",
                idempotencyKey,
                fingerprint,
                CREATED_AT);
    }

    private void insertAccount(
            UUID accountId,
            String accountNumber) throws SQLException {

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
                     VALUES (?, ?, ?, 1000.00, 'TRY', 'ACTIVE', 0, ?)
                     """)) {

            statement.setObject(1, accountId);
            statement.setString(2, accountNumber);
            statement.setString(3, OWNER_SUBJECT);
            statement.setTimestamp(4, java.sql.Timestamp.from(CREATED_AT));

            statement.executeUpdate();
        }
    }

    private void insertTransferDirect(
            InternalTransfer transfer) throws SQLException {

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     """
                     INSERT INTO internal_transfers (
                         id,
                         correlation_id,
                         owner_subject,
                         from_account_id,
                         to_account_id,
                         amount,
                         currency,
                         idempotency_key,
                         request_fingerprint,
                         created_at
                     )
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                     """)) {

            statement.setObject(1, transfer.id());
            statement.setObject(2, transfer.correlationId());
            statement.setString(3, transfer.ownerSubject());
            statement.setObject(4, transfer.fromAccountId());
            statement.setObject(5, transfer.toAccountId());
            statement.setBigDecimal(6, transfer.amount());
            statement.setString(7, transfer.currency());
            statement.setString(8, transfer.idempotencyKey());
            statement.setString(9, transfer.requestFingerprint());
            statement.setTimestamp(
                    10,
                    java.sql.Timestamp.from(transfer.createdAt()));

            statement.executeUpdate();
        }
    }
}

package com.fintech.transfer.integration.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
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

import com.fintech.transfer.application.messaging.TransferCommandEventTypes;
import com.fintech.transfer.application.messaging.event.CreditFailedEvent;
import com.fintech.transfer.application.messaging.event.DebitCompensatedEvent;
import com.fintech.transfer.application.messaging.event.DebitCompletedEvent;
import com.fintech.transfer.application.service.TransferCreationService;
import com.fintech.transfer.application.service.TransferEventHandlingService;
import com.fintech.transfer.domain.exception.InvalidTransferStateTransitionException;
import com.fintech.transfer.domain.model.BankCode;
import com.fintech.transfer.domain.model.Transfer;
import com.fintech.transfer.domain.port.in.InitiateTransferUseCase;

@Testcontainers
@SpringBootTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TransferEventHandlingIntegrationTest {

        @SuppressWarnings("unused")
        private static final String TRIGGER_NAME = "trg_reject_credit_requested_test";

        @SuppressWarnings("unused")
        private static final String FUNCTION_NAME = "reject_credit_requested_outbox_test";

        @SuppressWarnings("resource")
        @Container
        static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
                        .withDatabaseName("transfer_event_test_db")
                        .withUsername("transfer_event_test_user")
                        .withPassword("transfer_event_test_password");

        @DynamicPropertySource
        static void registerDataSourceProperties(
                        DynamicPropertyRegistry registry) {
                registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
                registry.add("spring.datasource.username", POSTGRES::getUsername);
                registry.add("spring.datasource.password", POSTGRES::getPassword);
        }

        @Autowired
        private JdbcTemplate jdbcTemplate;

        @Autowired
        private TransferCreationService transferCreationService;

        @Autowired
        private TransferEventHandlingService eventHandlingService;

        @BeforeEach
        void cleanDatabase() {
                dropFailureTrigger();

                jdbcTemplate.update("DELETE FROM inbox_messages");
                jdbcTemplate.update("DELETE FROM outbox_events");
                jdbcTemplate.update("DELETE FROM saga_state");
                jdbcTemplate.update("DELETE FROM transfers");
        }

        @AfterEach
        void cleanupDatabaseTrigger() {
                dropFailureTrigger();
        }

        @Test
        void shouldUpdateSagaAndWriteCreditCommandAtomically() {
                Transfer transfer = createDebitRequestedTransfer();
                DebitCompletedEvent event = createDebitCompletedEvent(transfer);
                String expectedCreditEventType = TransferCommandEventTypes.creditRequested(
                                transfer.getDestinationBank());

                boolean processed = eventHandlingService.handle(event);

                assertThat(processed).isTrue();

                assertThat(statusOf(transfer.getId()))
                                .isEqualTo("CREDIT_REQUESTED");

                assertThat(sagaStepOf(transfer.getId()))
                                .isEqualTo("CREDIT");

                assertThat(inboxCount(event.eventId()))
                                .isEqualTo(1L);

                assertThat(outboxCount(
                                transfer.getId(),
                                expectedCreditEventType)).isEqualTo(1L);

                String commandAccountId = jdbcTemplate.queryForObject(
                                """
                                                SELECT payload ->> 'accountId'
                                                FROM outbox_events
                                                WHERE aggregate_id = ?
                                                  AND event_type = ?
                                                """,
                                String.class,
                                transfer.getId(),
                                expectedCreditEventType);

                assertThat(commandAccountId)
                                .isEqualTo(transfer.getToAccountId().toString());
        }

        @Test
        void shouldNotCreateSecondCreditCommandForDuplicateEvent() {
                Transfer transfer = createDebitRequestedTransfer();
                DebitCompletedEvent event = createDebitCompletedEvent(transfer);
                String expectedCreditEventType = TransferCommandEventTypes.creditRequested(
                                transfer.getDestinationBank());

                assertThat(eventHandlingService.handle(event)).isTrue();
                assertThat(eventHandlingService.handle(event)).isFalse();

                assertThat(statusOf(transfer.getId()))
                                .isEqualTo("CREDIT_REQUESTED");

                assertThat(inboxCount(event.eventId()))
                                .isEqualTo(1L);

                assertThat(outboxCount(
                                transfer.getId(),
                                expectedCreditEventType)).isEqualTo(1L);
        }

        @Test
        void shouldRollbackInboxSagaAndOutboxWhenCommandInsertFails() {
                Transfer transfer = createDebitRequestedTransfer();
                DebitCompletedEvent event = createDebitCompletedEvent(transfer);
                String expectedCreditEventType = TransferCommandEventTypes.creditRequested(
                                transfer.getDestinationBank());
                String expectedDebitEventType = TransferCommandEventTypes.debitRequested(
                                transfer.getSourceBank());

                installFailureTrigger(expectedCreditEventType);

                assertThatThrownBy(() -> eventHandlingService.handle(event))
                                .isInstanceOf(RuntimeException.class);

                assertThat(statusOf(transfer.getId()))
                                .isEqualTo("DEBIT_REQUESTED");

                assertThat(sagaStepOf(transfer.getId()))
                                .isEqualTo("DEBIT");

                assertThat(inboxCount(event.eventId()))
                                .isZero();

                assertThat(outboxCount(
                                transfer.getId(),
                                expectedCreditEventType)).isZero();

                assertThat(outboxCount(
                                transfer.getId(),
                                expectedDebitEventType)).isEqualTo(1L);
        }

        @Test
        void shouldFinishBankBToATransferAfterDebitCompensatedAndIgnoreDuplicate()
                        throws Exception {

                // Bank B -> Bank A transferini COMPENSATING durumuna getir.
                Transfer transfer = createBankBToACompensatingTransfer();

                assertThat(statusOf(transfer.getId()))
                                .isEqualTo("COMPENSATING");

                assertThat(sagaStepOf(transfer.getId()))
                                .isEqualTo("COMPENSATION");

                assertThat(outboxCount(
                                transfer.getId(),
                                "debit-compensate-bank-b")).isEqualTo(1L);

                DebitCompensatedEvent event = new DebitCompensatedEvent(
                                UUID.randomUUID(),
                                transfer.getCorrelationId(),
                                UUID.randomUUID(),
                                Instant.now());

                // 1. Compensation event'i ilk kez i�leniyor.
                assertThat(eventHandlingService.handle(event))
                                .isTrue();

                assertThat(statusOf(transfer.getId()))
                                .isEqualTo("COMPENSATED");

                assertThat(sagaStepOf(transfer.getId()))
                                .isEqualTo("FINISHED");

                assertThat(inboxCount(event.eventId()))
                                .isEqualTo(1L);

                // 2. Ayn� event tekrar geldi�inde ikinci kez i�lenmemeli.
                assertThat(eventHandlingService.handle(event))
                                .isFalse();

                assertThat(statusOf(transfer.getId()))
                                .isEqualTo("COMPENSATED");

                assertThat(sagaStepOf(transfer.getId()))
                                .isEqualTo("FINISHED");

                assertThat(inboxCount(event.eventId()))
                                .isEqualTo(1L);

                // Compensation komutu da ikinci kez olu�turulmamal�.
                assertThat(outboxCount(
                                transfer.getId(),
                                "debit-compensate-bank-b")).isEqualTo(1L);
        }

        @Test
        void shouldRollbackInboxWhenDebitCompensatedArrivesBeforeCompensation()
                        throws Exception {

                Transfer transfer = createDebitRequestedTransfer();
                String expectedDebitEventType = TransferCommandEventTypes.debitRequested(
                                transfer.getSourceBank());

                DebitCompensatedEvent event = new DebitCompensatedEvent(
                                UUID.randomUUID(),
                                transfer.getCorrelationId(),
                                UUID.randomUUID(),
                                Instant.now());

                assertThatThrownBy(() -> eventHandlingService.handle(event))
                                .isInstanceOf(InvalidTransferStateTransitionException.class);

                // Transfer ve Saga başlangıç durumunda kalmalı.
                assertThat(statusOf(transfer.getId()))
                                .isEqualTo("DEBIT_REQUESTED");

                assertThat(sagaStepOf(transfer.getId()))
                                .isEqualTo("DEBIT");

                // Event transaction'ı rollback olduğundan Inbox kaydı da kalmamalı.
                assertThat(inboxCount(event.eventId()))
                                .isZero();

                // Başlangıçtaki debit komutu dışında yeni Outbox mesajı oluşmamalı.
                assertThat(outboxCount(
                                transfer.getId(),
                                expectedDebitEventType)).isEqualTo(1L);
        }

        private Transfer createDebitRequestedTransfer() {
                UUID recipientAccountId = UUID.randomUUID();

                return transferCreationService.create(
                                new InitiateTransferUseCase.InitiateTransferCommand(
                                                new BigDecimal("125.00"),
                                                "TRY",
                                                UUID.randomUUID(),
                                                "BANK-B-001",
                                                "event-integration-" + UUID.randomUUID(),
                                                "customer-user-1"),
                                recipientAccountId);
        }

        private DebitCompletedEvent createDebitCompletedEvent(
                        Transfer transfer) {
                return new DebitCompletedEvent(
                                UUID.randomUUID(),
                                transfer.getCorrelationId(),
                                UUID.randomUUID(),
                                Instant.now());
        }

        private Transfer createBankBToACompensatingTransfer() {

                Transfer transfer = transferCreationService.create(
                                new InitiateTransferUseCase.InitiateTransferCommand(
                                                new BigDecimal("125.00"),
                                                "TRY",
                                                UUID.randomUUID(),
                                                "BANK-A-001",
                                                "bank-b-to-a-event-" + UUID.randomUUID(),
                                                "customer-user-1",
                                                BankCode.BANK_B,
                                                BankCode.BANK_A),
                                UUID.randomUUID());

                // Bank B debit basarili.
                DebitCompletedEvent debitCompletedEvent = new DebitCompletedEvent(
                                UUID.randomUUID(),
                                transfer.getCorrelationId(),
                                UUID.randomUUID(),
                                Instant.now());

                assertThat(eventHandlingService.handle(debitCompletedEvent))
                                .isTrue();

                // Bank A credit basarisiz.
                CreditFailedEvent creditFailedEvent = new CreditFailedEvent(
                                UUID.randomUUID(),
                                transfer.getCorrelationId(),
                                "CREDIT_DESTINATION_UNAVAILABLE",
                                Instant.now());

                assertThat(eventHandlingService.handle(creditFailedEvent))
                                .isTrue();

                return transfer;
        }

        private String statusOf(UUID transferId) {
                return jdbcTemplate.queryForObject(
                                "SELECT status FROM transfers WHERE id = ?",
                                String.class,
                                transferId);
        }

        private String sagaStepOf(UUID transferId) {
                return jdbcTemplate.queryForObject(
                                "SELECT current_step FROM saga_state WHERE transfer_id = ?",
                                String.class,
                                transferId);
        }

        private Long inboxCount(UUID eventId) {
                return jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM inbox_messages WHERE event_id = ?",
                                Long.class,
                                eventId);
        }

        private Long outboxCount(UUID transferId, String eventType) {
                return jdbcTemplate.queryForObject(
                                """
                                                SELECT COUNT(*)
                                                FROM outbox_events
                                                WHERE aggregate_id = ?
                                                  AND event_type = ?
                                                """,
                                Long.class,
                                transferId,
                                eventType);
        }

        private void installFailureTrigger(String rejectedEventType) {
                jdbcTemplate.execute("""
                                CREATE OR REPLACE FUNCTION reject_credit_requested_outbox_test()
                                RETURNS TRIGGER AS $$
                                BEGIN
                                    IF NEW.event_type = '%s' THEN
                                        RAISE EXCEPTION
                                            'Forced Outbox failure for atomicity test';
                                    END IF;

                                    RETURN NEW;
                                END;
                                $$ LANGUAGE plpgsql
                                """.formatted(rejectedEventType));

                jdbcTemplate.execute("""
                                CREATE TRIGGER trg_reject_credit_requested_test
                                BEFORE INSERT ON outbox_events
                                FOR EACH ROW
                                EXECUTE FUNCTION reject_credit_requested_outbox_test()
                                """);
        }

        private void dropFailureTrigger() {
                jdbcTemplate.execute(
                                "DROP TRIGGER IF EXISTS trg_reject_credit_requested_test "
                                                + "ON outbox_events");

                jdbcTemplate.execute(
                                "DROP FUNCTION IF EXISTS "
                                                + "reject_credit_requested_outbox_test()");
        }
}

package com.fintech.payment.b.infrastructure.messaging.kafka;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.payment.b.application.messaging.command.DebitCompensationCommand;
import com.fintech.payment.b.application.messaging.command.DebitRequestedCommand;
import com.fintech.payment.b.application.outbox.OutboxRelay;
import com.fintech.payment.b.application.service.DebitCommandHandlingService;
import com.fintech.payment.b.support.PaymentBKafkaTestResource;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
@QuarkusTestResource(PaymentBKafkaTestResource.class)
class DebitCompensationKafkaEndToEndIntegrationTest {

    private static final Instant INITIAL_AT =
            Instant.parse("2026-10-20T09:00:00Z");

    private static final String OWNER_SUBJECT =
            "payment-b-debit-compensation-e2e-user";

    @Inject
    DataSource dataSource;

    @Inject
    ObjectMapper objectMapper;

    @Inject
    DebitCommandHandlingService debitHandlingService;

    @Inject
    OutboxRelay outboxRelay;

    @ConfigProperty(name = "kafka.bootstrap.servers")
    String bootstrapServers;

    @BeforeEach
    void cleanDatabase() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {

            statement.executeUpdate("DELETE FROM outbox_events");
            statement.executeUpdate("DELETE FROM inbox_messages");
            statement.executeUpdate("DELETE FROM ledger_entries");
            statement.executeUpdate("DELETE FROM account_openings");
            statement.executeUpdate("DELETE FROM accounts");
        }
    }

    @Test
    void shouldProcessDebitCompensationCommandThroughKafka()
            throws Exception {

        UUID accountId = createAccount(new BigDecimal("100.00"));

        UUID transferId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();

        /*
         * Önce başarılı bir debit oluşturuyoruz.
         *
         * Bu testin odağı compensation Kafka consumer olduğu için
         * orijinal debit'i burada doğrudan application service
         * üzerinden oluşturuyoruz.
         */
        DebitRequestedCommand debitCommand = new DebitRequestedCommand(
                UUID.randomUUID(),
                correlationId,
                transferId,
                OWNER_SUBJECT,
                "debit-" + UUID.randomUUID(),
                accountId,
                new BigDecimal("25.00"),
                "TRY"
        );

        assertEquals(
                DebitCommandHandlingService.Result.PROCESSED,
                debitHandlingService.handle(debitCommand)
        );

        assertMoney("75.00", readBalance(accountId));

        DebitCompensationCommand compensationCommand =
                new DebitCompensationCommand(
                        UUID.randomUUID(),
                        correlationId,
                        transferId,
                        "compensation-" + UUID.randomUUID(),
                        accountId,
                        new BigDecimal("25.00"),
                        "TRY",
                        "DESTINATION_CREDIT_FAILED"
                );

        /*
         * Compensation komutunu gerçek Kafka broker'ına gönderiyoruz.
         */
        sendCompensationCommand(compensationCommand);

        /*
         * Kafka consumer'ın mesajı tüketmesini ve transaction'ı
         * tamamlamasını bekliyoruz.
         */
        awaitCompensation(accountId);

        assertMoney("100.00", readBalance(accountId));

        assertEquals(1L, countLedgerByType("DEBIT"));
        assertEquals(1L, countLedgerByType("REVERSAL"));

        assertEquals(2L, countRows("inbox_messages"));

        assertEquals(
                1L,
                countOutbox("debit-compensated"));

        assertEquals(
                readLedgerEntryId("REVERSAL"),
                readOutboxReversalLedgerEntryId());

        /*
         * Debit ve compensation için oluşan Outbox mesajlarını
         * gerçek Kafka broker'ına yayınla.
         *
         * Bu senaryoda iki mesaj bekliyoruz:
         * 1. debit-completed
         * 2. debit-compensated
         */
        assertEquals(
                2,
                outboxRelay.publishPendingBatch(10));

        /*
         * Bank B'nin yayınladığı compensation event'ini
         * ortak event topic'inden gerçek Kafka consumer ile oku.
         */
        ConsumerRecord<String, String> eventRecord = awaitRecord(
                PaymentBKafkaTopics.DEBIT_COMPENSATED,
                correlationId);

        JsonNode event = objectMapper.readTree(eventRecord.value());

        assertEquals(
                correlationId.toString(),
                eventRecord.key());

        assertEquals(
                correlationId.toString(),
                event.path("correlationId").asText());

        assertEquals(
                false,
                event.path("eventId").asText().isBlank());

        assertEquals(
                false,
                event.path("reversalLedgerEntryId").asText().isBlank());

        assertEquals(
                false,
                event.path("compensatedAt").asText().isBlank());

        // Outbox kaydı PUBLISHED durumuna geçmiş olmalı.
        assertEquals(
                1L,
                countOutboxByStatus("debit-compensated", "PUBLISHED"));
    }

    private void sendCompensationCommand(
            DebitCompensationCommand command
    ) throws Exception {

        Properties properties = new Properties();

        properties.put(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                bootstrapServers
        );

        properties.put(
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class.getName()
        );

        properties.put(
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class.getName()
        );

        properties.put(ProducerConfig.ACKS_CONFIG, "all");

        try (KafkaProducer<String, String> producer =
                     new KafkaProducer<>(properties)) {

            String payload = objectMapper.writeValueAsString(command);

            ProducerRecord<String, String> record = new ProducerRecord<>(
                    com.fintech.payment.b.infrastructure.messaging.kafka.PaymentBKafkaTopics.BANK_B_DEBIT_COMPENSATE,
                    command.correlationId().toString(),
                    payload
            );

            producer.send(record).get(10, TimeUnit.SECONDS);
        }
    }

    private UUID createAccount(BigDecimal balance) throws SQLException {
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
                        VALUES (?, ?, ?, ?, 'TRY', 'ACTIVE', 0, ?)
                        """)) {

            statement.setObject(1, accountId);
            statement.setString(2, "COMP-E2E-" + accountId);
            statement.setString(3, OWNER_SUBJECT);
            statement.setBigDecimal(4, balance);
            statement.setTimestamp(5, Timestamp.from(INITIAL_AT));

            statement.executeUpdate();
        }

        return accountId;
    }

    private void awaitCompensation(UUID accountId) throws Exception {
        Instant deadline = Instant.now().plusSeconds(20);

        while (Instant.now().isBefore(deadline)) {
            boolean balanceRestored =
                    readBalance(accountId).compareTo(
                            new BigDecimal("100.00")) == 0;

            boolean reversalCreated =
                    countLedgerByType("REVERSAL") == 1;

            boolean eventCreated =
                    countOutbox("debit-compensated") == 1;

            if (balanceRestored && reversalCreated && eventCreated) {
                return;
            }

            Thread.sleep(100);
        }

        throw new AssertionError(
                "Debit compensation was not processed by Kafka consumer "
                        + "within the expected time");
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

    private long countLedgerByType(String entryType)
            throws SQLException {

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

    private long countOutbox(String eventType) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        """
                        SELECT COUNT(*)
                        FROM outbox_events
                        WHERE event_type = ?
                        """)) {

            statement.setString(1, eventType);

            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private long countRows(String tableName) throws SQLException {
        if (!"inbox_messages".equals(tableName)) {
            throw new IllegalArgumentException("Unsupported table");
        }

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rs = statement.executeQuery(
                        "SELECT COUNT(*) FROM " + tableName)) {

            rs.next();
            return rs.getLong(1);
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
                        "Debit compensation Outbox event not found");
            }

            return rs.getString(1);
        }
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual),
                "Expected monetary amount: " + expected
        );
    }

    private ConsumerRecord<String, String> awaitRecord(
            String topic,
            UUID correlationId
    ) throws Exception {

        Properties properties = new Properties();

        properties.put(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                bootstrapServers
        );

        properties.put(
                ConsumerConfig.GROUP_ID_CONFIG,
                "payment-b-event-verification-" + UUID.randomUUID()
        );

        properties.put(
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest"
        );

        properties.put(
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG,
                false
        );

        properties.put(
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class.getName()
        );

        properties.put(
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class.getName()
        );

        long deadline = System.nanoTime()
                + Duration.ofSeconds(20).toNanos();

        try (KafkaConsumer<String, String> consumer =
                     new KafkaConsumer<>(properties)) {

            consumer.subscribe(List.of(topic));

            while (System.nanoTime() < deadline) {
                var records = consumer.poll(Duration.ofMillis(250));

                for (ConsumerRecord<String, String> record : records) {
                    JsonNode payload = objectMapper.readTree(record.value());

                    if (correlationId.toString().equals(
                            payload.path("correlationId").asText())) {
                        return record;
                    }
                }
            }
        }

        throw new AssertionError(
                "Timed out waiting for topic "
                        + topic
                        + " and correlationId "
                        + correlationId
        );
    }

    private long countOutboxByStatus(
            String eventType,
            String status
    ) throws SQLException {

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
}

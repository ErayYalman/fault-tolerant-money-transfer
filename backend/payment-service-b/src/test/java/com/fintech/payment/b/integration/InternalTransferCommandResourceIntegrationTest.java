package com.fintech.payment.b.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.payment.b.support.PaymentBPostgresTestResource;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

import jakarta.inject.Inject;

@QuarkusTest
@QuarkusTestResource(PaymentBPostgresTestResource.class)
class InternalTransferCommandResourceIntegrationTest {

    private static final String OWNER = "customer";

    private static final String OTHER_OWNER = "another-customer";

    private static final Instant INITIAL_AT =
            Instant.parse("2026-11-28T10:00:00Z");

    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @TestHTTPResource("/api/v1/bank-b/accounts/internal-transfers")
    URL endpoint;

    @Inject
    DataSource dataSource;

    @Inject
    ObjectMapper objectMapper;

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
    @TestSecurity(user = OWNER, roles = {"CUSTOMER"})
    void shouldCompleteTransferAndReturn201ThenReplayWith200()
            throws Exception {

        UUID sourceId = createAccount(
                OWNER,
                "BANK-B-HTTP-SOURCE-001",
                new BigDecimal("1000.00"),
                "ACTIVE");

        UUID destinationId = createAccount(
                OWNER,
                "BANK-B-HTTP-DESTINATION-001",
                new BigDecimal("200.00"),
                "ACTIVE");

        String requestBody = requestBody(
                sourceId,
                destinationId,
                "100.00",
                "http-transfer-replay-001");

        HttpResponse<String> first = post(requestBody);
        HttpResponse<String> second = post(requestBody);

        assertEquals(
                201,
                first.statusCode(),
                "Unexpected response: " + first.body());

        assertEquals(
                200,
                second.statusCode(),
                "Unexpected response: " + second.body());

        JsonNode firstBody = objectMapper.readTree(first.body());
        JsonNode secondBody = objectMapper.readTree(second.body());

        assertEquals("COMPLETED", firstBody.path("status").asText());
        assertFalse(firstBody.path("replayed").asBoolean());

        assertTrue(secondBody.path("replayed").asBoolean());

        assertEquals(
                firstBody.path("transferId").asText(),
                secondBody.path("transferId").asText());

        assertMoney("900.00", readBalance(sourceId));
        assertMoney("300.00", readBalance(destinationId));

        assertEquals(1L, count("SELECT COUNT(*) FROM internal_transfers"));
        assertEquals(2L, count("SELECT COUNT(*) FROM ledger_entries"));
    }

    @Test
    @TestSecurity(user = OWNER, roles = {"CUSTOMER"})
    void shouldReturn409WhenIdempotencyKeyIsReusedWithDifferentContent()
            throws Exception {

        UUID sourceId = createAccount(
                OWNER,
                "BANK-B-HTTP-SOURCE-002",
                new BigDecimal("1000.00"),
                "ACTIVE");

        UUID destinationId = createAccount(
                OWNER,
                "BANK-B-HTTP-DESTINATION-002",
                new BigDecimal("200.00"),
                "ACTIVE");

        HttpResponse<String> first = post(requestBody(
                sourceId,
                destinationId,
                "100.00",
                "http-transfer-conflict-001"));

        HttpResponse<String> second = post(requestBody(
                sourceId,
                destinationId,
                "150.00",
                "http-transfer-conflict-001"));

        assertEquals(201, first.statusCode());
        assertEquals(409, second.statusCode());

        JsonNode error = objectMapper.readTree(second.body());
        assertEquals(409, error.path("status").asInt());

        assertMoney("900.00", readBalance(sourceId));
        assertMoney("300.00", readBalance(destinationId));

        assertEquals(1L, count("SELECT COUNT(*) FROM internal_transfers"));
        assertEquals(2L, count("SELECT COUNT(*) FROM ledger_entries"));
    }

    @Test
    @TestSecurity(user = OWNER, roles = {"CUSTOMER"})
    void shouldReturn404WhenDestinationBelongsToAnotherCustomer()
            throws Exception {

        UUID sourceId = createAccount(
                OWNER,
                "BANK-B-HTTP-SOURCE-003",
                new BigDecimal("1000.00"),
                "ACTIVE");

        UUID destinationId = createAccount(
                OTHER_OWNER,
                "BANK-B-HTTP-FOREIGN-003",
                new BigDecimal("200.00"),
                "ACTIVE");

        HttpResponse<String> response = post(requestBody(
                sourceId,
                destinationId,
                "100.00",
                "http-transfer-foreign-001"));

        assertEquals(404, response.statusCode());

        assertMoney("1000.00", readBalance(sourceId));
        assertMoney("200.00", readBalance(destinationId));

        assertEquals(0L, count("SELECT COUNT(*) FROM internal_transfers"));
        assertEquals(0L, count("SELECT COUNT(*) FROM ledger_entries"));
    }

    @Test
    @TestSecurity(user = OWNER, roles = {"CUSTOMER"})
    void shouldReturn422WhenDestinationIsFrozen()
            throws Exception {

        UUID sourceId = createAccount(
                OWNER,
                "BANK-B-HTTP-SOURCE-004",
                new BigDecimal("1000.00"),
                "ACTIVE");

        UUID destinationId = createAccount(
                OWNER,
                "BANK-B-HTTP-FROZEN-004",
                new BigDecimal("200.00"),
                "FROZEN");

        HttpResponse<String> response = post(requestBody(
                sourceId,
                destinationId,
                "100.00",
                "http-transfer-frozen-001"));

        assertEquals(422, response.statusCode());

        assertMoney("1000.00", readBalance(sourceId));
        assertMoney("200.00", readBalance(destinationId));

        assertEquals(0L, count("SELECT COUNT(*) FROM internal_transfers"));
        assertEquals(0L, count("SELECT COUNT(*) FROM ledger_entries"));
    }

    @Test
    @TestSecurity(user = OWNER, roles = {"CUSTOMER"})
    void shouldReturn400ForInvalidAmount() throws Exception {

        UUID sourceId = UUID.randomUUID();
        UUID destinationId = UUID.randomUUID();

        HttpResponse<String> response = post(requestBody(
                sourceId,
                destinationId,
                "0.00",
                "http-transfer-invalid-001"));

        assertEquals(400, response.statusCode());

        assertEquals(0L, count("SELECT COUNT(*) FROM internal_transfers"));
    }

    @Test
    void shouldRejectRequestWithoutAuthentication() throws Exception {

        HttpResponse<String> response = post("{}");

        assertEquals(401, response.statusCode());
    }

    @Test
    @TestSecurity(user = "operations-user", roles = {"OPERATIONS"})
    void shouldRejectAuthenticatedUserWithoutCustomerRole()
            throws Exception {

        HttpResponse<String> response = post("{}");

        assertEquals(403, response.statusCode());
    }

    private HttpResponse<String> post(String body) throws Exception {
        return HTTP_CLIENT.send(
                HttpRequest.newBuilder(URI.create(endpoint.toString()))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private String requestBody(
            UUID sourceId,
            UUID destinationId,
            String amount,
            String idempotencyKey) {

        return """
                {
                    "amount": %s,
                    "currency": "TRY",
                    "fromAccountId": "%s",
                    "toAccountId": "%s",
                    "idempotencyKey": "%s"
                }
                """.formatted(
                amount,
                sourceId,
                destinationId,
                idempotencyKey);
    }

    private UUID createAccount(
            String owner,
            String accountNumber,
            BigDecimal balance,
            String status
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
                    throw new AssertionError("Account not found");
                }

                return rs.getBigDecimal(1);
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

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but got " + actual);
    }
}
